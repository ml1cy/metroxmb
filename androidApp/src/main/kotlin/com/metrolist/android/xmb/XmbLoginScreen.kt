package com.metrolist.android.xmb

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.metrolist.android.utils.startActivitySafely
import com.metrolist.innertubex.models.response.AccountsListResponse
import com.metrolist.shared.auth.AccountDiscoveryAction
import com.metrolist.shared.auth.AuthManager
import com.metrolist.shared.auth.accountDiscoveryAction
import com.metrolist.shared.auth.selectionDataSyncId
import com.metrolist.shared.auth.singleAccountDataSyncId
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.authentication_data_extraction_failed
import com.metrolist.shared.generated.resources.cancel
import com.metrolist.shared.generated.resources.channel_switch_browse_hint
import com.metrolist.shared.generated.resources.choose_youtube_channel
import com.metrolist.shared.generated.resources.choose_youtube_channel_description
import com.metrolist.shared.generated.resources.complete_sign_in
import com.metrolist.shared.generated.resources.continue_action
import com.metrolist.shared.generated.resources.error
import com.metrolist.shared.generated.resources.loading
import com.metrolist.shared.generated.resources.login_failed_with_error
import com.metrolist.shared.generated.resources.page_load_failed_with_error
import com.metrolist.shared.generated.resources.retry
import com.metrolist.shared.generated.resources.sign_in_on_tv
import com.metrolist.shared.generated.resources.sign_in_to_youtube_music
import com.metrolist.shared.generated.resources.switch_youtube_channel
import com.metrolist.shared.generated.resources.token_login
import com.metrolist.shared.generated.resources.tv_sign_in_warning
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.LocalIsTv
import com.metrolist.shared.ui.sanitizeDataSyncId
import com.metrolist.shared.utils.BlockScreenshots
import com.metrolist.shared.utils.Logger
import com.metrolist.shared.xmb.screens.XmbFrameButton
import com.metrolist.shared.xmb.screens.XmbNoticeScreen
import com.metrolist.shared.xmb.screens.XmbWebFrame
import com.metrolist.shared.youtube.logging.YtLogger
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

private enum class LoginStage {
    Authenticating,
    CheckingAccounts,
    SelectingAccount,
    BrowsingAccounts,
    SwitchingAccount,
    Completing,
}

internal data class AuthData(
    val cookie: String,
    val visitorData: String,
    val dataSyncId: String,
    val authUser: String,
)

internal suspend fun awaitLoginAuthData(
    cookie: String?,
    visitorData: Deferred<String?>,
    dataSyncId: Deferred<String?>,
    authUser: Deferred<String?>,
): AuthData? =
    withTimeoutOrNull(5_000) {
        fun String?.configValue() = this?.takeUnless { it.isBlank() || it == "null" || it == "undefined" }
        val visitor = visitorData.await().configValue()
        if (cookie.isNullOrEmpty() || visitor == null) return@withTimeoutOrNull null
        AuthData(
            cookie,
            visitor,
            dataSyncId
                .await()
                .configValue()
                ?.let(::sanitizeDataSyncId)
                .orEmpty(),
            authUser.await().configValue().orEmpty(),
        )
    }

internal enum class LoginNavigationAction {
    LOAD_IN_CURRENT_WEBVIEW,
    LOAD_IN_MAIN_WEBVIEW,
    BLOCK,
}

internal fun loginNavigationAction(
    url: String,
    isPopup: Boolean,
): LoginNavigationAction {
    if (isPopup && url.equals("about:blank", ignoreCase = true)) {
        return LoginNavigationAction.LOAD_IN_CURRENT_WEBVIEW
    }
    val uri = runCatching { Url(url) }.getOrNull() ?: return LoginNavigationAction.BLOCK
    if (uri.protocol.name != "https" || uri.host.isEmpty() || uri.port != 443 || uri.user != null || uri.password != null) {
        return LoginNavigationAction.BLOCK
    }
    // Workspace accounts can redirect to an institution's identity provider.
    return if (isPopup) LoginNavigationAction.LOAD_IN_MAIN_WEBVIEW else LoginNavigationAction.LOAD_IN_CURRENT_WEBVIEW
}

@SuppressLint("SetJavaScriptEnabled")
private fun WebSettings.configureForLogin(userAgent: String) {
    javaScriptEnabled = true
    domStorageEnabled = true
    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    allowFileAccess = false
    allowContentAccess = false
    setSupportZoom(true)
    builtInZoomControls = true
    displayZoomControls = false
    cacheMode = WebSettings.LOAD_DEFAULT
    setSupportMultipleWindows(true)
    userAgentString = userAgent
}

private fun WebView.disposeLoginWebView() {
    stopLoading()
    removeAllViews()
    destroy()
}

/**
 * YouTube Music sign-in (or a channel switch) the XMB way: Google's page in an XMB frame; the
 * channel choice, errors and waits are XMB notices over it. A new sign-in restarts the app, as
 * the stock screen did; a channel switch calls [onDone]. [onTokenLogin] is the TV's alternative.
 */
@SuppressLint("JavascriptInterface")
@Composable
internal fun XmbLoginScreen(
    onDone: () -> Unit,
    onTokenLogin: () -> Unit,
    isSwitchingChannel: Boolean = false,
) {
    BlockScreenshots()

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val authManager = remember { AuthManager() }
    var loginStage by remember { mutableStateOf(LoginStage.Authenticating) }
    var isLoading by remember { mutableStateOf(true) }
    var onYouTubeMusic by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val loginError = stringResource(Res.string.login_failed_with_error, stringResource(Res.string.error))
    val isTv = LocalIsTv.current
    var tvWarningAccepted by remember { mutableStateOf(!isTv) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val popupWebViews = remember { mutableSetOf<WebView>() }
    var pendingAccounts by remember { mutableStateOf<List<AccountsListResponse.Account>?>(null) }

    fun navigateToSignInUrl(signinUrl: String?) {
        val url = signinUrl ?: return
        val absoluteUrl =
            when {
                url.startsWith("http://") || url.startsWith("https://") -> url
                url.startsWith("/") -> "https://music.youtube.com$url"
                else -> "https://music.youtube.com/$url"
            }
        loginStage = LoginStage.SwitchingAccount
        webViewRef?.loadUrl(absoluteUrl)
    }

    suspend fun extractAuthData(webView: WebView?): AuthData? {
        val view = webView ?: return null
        val uri = runCatching { Url(view.url ?: return null) }.getOrNull() ?: return null
        if (uri.protocol.name != "https" || uri.host != "music.youtube.com" || uri.port != 443 || uri.user != null ||
            uri.password != null
        ) {
            return null
        }
        val cookie = CookieManager.getInstance().getCookie("https://music.youtube.com")

        fun readConfig(key: String): Deferred<String?> {
            val result = CompletableDeferred<String?>()
            view.evaluateJavascript(
                "window.location.origin === 'https://music.youtube.com' && window.yt && window.yt.config_ ? window.yt.config_.$key : null",
            ) { value ->
                result.complete(runCatching { (Json.parseToJsonElement(value) as? JsonPrimitive)?.contentOrNull }.getOrNull())
            }
            return result
        }

        return awaitLoginAuthData(cookie, readConfig("VISITOR_DATA"), readConfig("DATASYNC_ID"), readConfig("SESSION_INDEX")).also {
            YtLogger.w(
                "LoginScreen",
                "Sign-in data cookie=${!cookie.isNullOrEmpty()} sapisid=${cookie?.contains("SAPISID=") == true} " +
                    "extracted=${it != null}",
            )
        }
    }

    suspend fun finalizeLogin(authData: AuthData) {
        currentCoroutineContext().ensureActive()
        try {
            if (
                !authManager.validateAndSaveCredentials(
                    cookie = authData.cookie,
                    visitorData = authData.visitorData,
                    dataSyncId = authData.dataSyncId,
                    authUser = authData.authUser,
                )
            ) {
                errorMessage = loginError
                loginStage = LoginStage.Authenticating
                return
            }
            SongLikeState.refreshLikesFromRemoteAsync()

            delay(300.milliseconds)

            webViewRef?.apply {
                stopLoading()
                clearHistory()
                clearCache(true)
                clearFormData()
            }

            if (isSwitchingChannel) {
                onDone()
            } else {
                context.packageManager
                    .getLaunchIntentForPackage(context.packageName)
                    ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK) }
                    ?.let(context::startActivitySafely)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w("XmbLoginScreen", "Login failed type=${e::class.simpleName}")
            errorMessage = loginError
            loginStage = LoginStage.Authenticating
        }
    }

    suspend fun checkAvailableAccounts(authData: AuthData) {
        loginStage = LoginStage.CheckingAccounts
        val accounts =
            try {
                authManager.fetchAccounts(
                    cookie = authData.cookie,
                    visitorData = authData.visitorData,
                    dataSyncId = authData.dataSyncId,
                    authUser = authData.authUser,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }

        YtLogger.w("LoginScreen", "Sign-in found ${accounts.size} accounts")
        when (accountDiscoveryAction(accounts.size, isSwitchingChannel)) {
            AccountDiscoveryAction.SELECT_ACCOUNT -> {
                pendingAccounts = accounts
                loginStage = LoginStage.SelectingAccount
            }

            AccountDiscoveryAction.BROWSE_ACCOUNTS -> {
                loginStage = LoginStage.BrowsingAccounts
            }

            AccountDiscoveryAction.COMPLETE_LOGIN -> {
                val dataSyncId = singleAccountDataSyncId(authData.dataSyncId, accounts)
                finalizeLogin(authData.copy(dataSyncId = dataSyncId))
            }
        }
    }

    fun chooseAccount(account: AccountsListResponse.Account) {
        if (account.isSelected || account.selectionDataSyncId("") != null) {
            loginStage = LoginStage.Completing
            scope.launch {
                val authData =
                    extractAuthData(webViewRef) ?: run {
                        errorMessage = getString(Res.string.authentication_data_extraction_failed)
                        loginStage = LoginStage.Authenticating
                        return@launch
                    }
                val identity = account.selectionDataSyncId(authData.dataSyncId)
                if (identity != null) {
                    finalizeLogin(authData.copy(dataSyncId = identity))
                } else if (!account.signinUrl.isNullOrBlank()) {
                    navigateToSignInUrl(account.signinUrl)
                } else {
                    errorMessage = loginError
                    loginStage = LoginStage.Authenticating
                }
            }
        } else if (!account.signinUrl.isNullOrBlank()) {
            navigateToSignInUrl(account.signinUrl)
        } else {
            errorMessage = loginError
            loginStage = LoginStage.Authenticating
        }
    }

    fun disposePopup(
        parent: WebView,
        popup: WebView,
    ) {
        parent.post { if (popupWebViews.remove(popup)) popup.disposeLoginWebView() }
    }

    fun handlePopupNavigation(
        parent: WebView,
        popup: WebView,
        url: String,
    ): Boolean =
        when (loginNavigationAction(url, isPopup = true)) {
            LoginNavigationAction.LOAD_IN_CURRENT_WEBVIEW -> {
                false
            }

            LoginNavigationAction.LOAD_IN_MAIN_WEBVIEW -> {
                parent.loadUrl(url)
                disposePopup(parent, popup)
                true
            }

            LoginNavigationAction.BLOCK -> {
                disposePopup(parent, popup)
                true
            }
        }

    DisposableEffect(Unit) {
        onDispose {
            popupWebViews.toList().forEach(WebView::disposeLoginWebView)
            popupWebViews.clear()
            webViewRef?.disposeLoginWebView()
        }
    }

    fun onPageFinishedForLogin(
        url: String?,
        completeSignIn: Boolean = false,
    ) {
        val pageUri = url?.toUri() ?: return
        onYouTubeMusic = pageUri.scheme == "https" && pageUri.host == "music.youtube.com"
        if (!onYouTubeMusic) return
        YtLogger.w("LoginScreen", "Sign-in page loaded stage=$loginStage manual=$completeSignIn")

        when (loginStage) {
            LoginStage.Authenticating -> {
                loginStage = LoginStage.CheckingAccounts
                scope.launch {
                    val authData =
                        extractAuthData(webViewRef) ?: run {
                            errorMessage = getString(Res.string.authentication_data_extraction_failed)
                            loginStage = LoginStage.Authenticating
                            return@launch
                        }
                    checkAvailableAccounts(authData)
                }
            }

            LoginStage.SwitchingAccount, LoginStage.BrowsingAccounts -> {
                if (loginStage == LoginStage.BrowsingAccounts && !completeSignIn) return
                loginStage = LoginStage.Completing
                scope.launch {
                    val authData =
                        extractAuthData(webViewRef) ?: run {
                            errorMessage = getString(Res.string.authentication_data_extraction_failed)
                            loginStage = LoginStage.Authenticating
                            return@launch
                        }
                    finalizeLogin(authData)
                }
            }

            else -> {}
        }
    }

    val completeLabel = stringResource(Res.string.complete_sign_in)
    Box(Modifier.fillMaxSize()) {
        XmbWebFrame(
            title = stringResource(if (isSwitchingChannel) Res.string.switch_youtube_channel else Res.string.sign_in_to_youtube_music),
            onBack = onDone,
            hint =
                if (loginStage ==
                    LoginStage.BrowsingAccounts
                ) {
                    stringResource(Res.string.channel_switch_browse_hint, completeLabel)
                } else {
                    null
                },
            buttons =
                if (loginStage == LoginStage.BrowsingAccounts && !isLoading) {
                    listOf(XmbFrameButton(completeLabel) { onPageFinishedForLogin(webViewRef?.url, completeSignIn = true) })
                } else {
                    emptyList()
                },
        ) {
            if (tvWarningAccepted) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { webViewContext ->
                        WebView(webViewContext).apply {
                            if (isTv) {
                                isFocusable = true
                                isFocusableInTouchMode = true
                                descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                                post { requestFocus(View.FOCUS_DOWN) }
                            }
                            webViewRef = this
                            webViewClient =
                                object : WebViewClient() {
                                    override fun onPageStarted(
                                        view: WebView,
                                        url: String?,
                                        favicon: Bitmap?,
                                    ) {
                                        super.onPageStarted(view, url, favicon)
                                        isLoading = true
                                    }

                                    override fun onPageFinished(
                                        view: WebView,
                                        url: String?,
                                    ) {
                                        isLoading = false
                                        onPageFinishedForLogin(url)
                                    }

                                    override fun doUpdateVisitedHistory(
                                        view: WebView,
                                        url: String?,
                                        isReload: Boolean,
                                    ) {
                                        super.doUpdateVisitedHistory(view, url, isReload)
                                        url?.toUri()?.let { onYouTubeMusic = it.scheme == "https" && it.host == "music.youtube.com" }
                                    }

                                    override fun onReceivedError(
                                        view: WebView,
                                        request: WebResourceRequest?,
                                        error: WebResourceError,
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        Timber.tag("XmbLoginScreen").e(
                                            "WebView error: ${error.description} (${error.errorCode}) for ${request?.url?.host}",
                                        )
                                        if (request?.isForMainFrame != true) return
                                        scope.launch { errorMessage = getString(Res.string.page_load_failed_with_error, error.description) }
                                        isLoading = false
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest,
                                    ): Boolean {
                                        if (!request.isForMainFrame) return false
                                        return handleNavigation(request.url)
                                    }

                                    private fun handleNavigation(uri: Uri): Boolean {
                                        val action = loginNavigationAction(uri.toString(), isPopup = false)
                                        if (action == LoginNavigationAction.BLOCK) {
                                            Timber.tag("LoginScreen").w("Blocked sign-in navigation to %s", uri.host)
                                        }
                                        return action != LoginNavigationAction.LOAD_IN_CURRENT_WEBVIEW
                                    }
                                }
                            settings.configureForLogin(WebSettings.getDefaultUserAgent(webViewContext))
                            webChromeClient =
                                object : WebChromeClient() {
                                    override fun onCreateWindow(
                                        view: WebView,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: Message,
                                    ): Boolean {
                                        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                                        val popup =
                                            WebView(view.context).apply {
                                                settings.configureForLogin(view.settings.userAgentString)
                                                webViewClient =
                                                    object : WebViewClient() {
                                                        override fun onPageStarted(
                                                            popupView: WebView,
                                                            url: String?,
                                                            favicon: Bitmap?,
                                                        ) {
                                                            super.onPageStarted(popupView, url, favicon)
                                                            url?.let {
                                                                handlePopupNavigation(
                                                                    parent = view,
                                                                    popup = popupView,
                                                                    url = it,
                                                                )
                                                            }
                                                        }

                                                        override fun shouldOverrideUrlLoading(
                                                            popupView: WebView,
                                                            request: WebResourceRequest,
                                                        ): Boolean {
                                                            if (!request.isForMainFrame) return false
                                                            return handlePopupNavigation(
                                                                parent = view,
                                                                popup = popupView,
                                                                url = request.url.toString(),
                                                            )
                                                        }
                                                    }
                                            }
                                        popupWebViews += popup
                                        transport.webView = popup
                                        resultMsg.sendToTarget()
                                        return true
                                    }
                                }
                            isLoading = true
                            loadUrl(
                                if (isSwitchingChannel) {
                                    "https://music.youtube.com"
                                } else {
                                    "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"
                                },
                            )
                        }
                    },
                )
                if (isTv) {
                    LaunchedEffect(Unit) {
                        delay(100.milliseconds)

                        webViewRef?.post { webViewRef?.requestFocus(View.FOCUS_DOWN) }
                    }
                }
            }
        }

        val cancel = stringResource(Res.string.cancel)
        val error = errorMessage
        val accounts = pendingAccounts
        when {
            !tvWarningAccepted -> {
                XmbNoticeScreen(
                    id = "tv_warning",
                    title = stringResource(Res.string.sign_in_on_tv),
                    message = stringResource(Res.string.tv_sign_in_warning),
                    buttons =
                        listOf(
                            XmbFrameButton(stringResource(Res.string.continue_action)) { tvWarningAccepted = true },
                            XmbFrameButton(stringResource(Res.string.token_login), onTokenLogin),
                            XmbFrameButton(cancel, onDone),
                        ),
                    onBack = onDone,
                )
            }

            error != null -> {
                XmbNoticeScreen(
                    id = "error:$error",
                    message = error,
                    buttons =
                        listOf(
                            XmbFrameButton(stringResource(Res.string.retry)) {
                                errorMessage = null
                                loginStage = LoginStage.Authenticating
                                webViewRef?.reload()
                            },
                            XmbFrameButton(cancel, onDone),
                        ),
                    onBack = onDone,
                    backdrop = false,
                )
            }

            loginStage == LoginStage.SelectingAccount && accounts != null -> {
                XmbNoticeScreen(
                    id = "accounts",
                    title = stringResource(Res.string.choose_youtube_channel),
                    message = stringResource(Res.string.choose_youtube_channel_description),
                    buttons =
                        accounts.map { account -> XmbFrameButton(account.displayName) { chooseAccount(account) } } +
                            XmbFrameButton(cancel, onDone),
                    onBack = onDone,
                    backdrop = false,
                )
            }

            loginStage == LoginStage.CheckingAccounts || loginStage == LoginStage.Completing -> {
                XmbNoticeScreen(id = "busy", message = stringResource(Res.string.loading), buttons = emptyList(), backdrop = false)
            }
        }
    }

    BackHandler(enabled = !isTv || tvWarningAccepted) {
        if (webViewRef?.canGoBack() == true && errorMessage == null &&
            loginStage == LoginStage.Authenticating
        ) {
            webViewRef?.goBack()
        } else {
            onDone()
        }
    }
}
