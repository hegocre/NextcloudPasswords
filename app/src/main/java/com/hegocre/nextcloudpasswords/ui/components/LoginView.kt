package com.hegocre.nextcloudpasswords.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.http.SslError
import android.os.Build
import android.security.KeyChain
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.webkit.ClientCertRequest
import android.webkit.WebResourceResponse
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.core.content.ContextCompat
import com.hegocre.nextcloudpasswords.ui.components.common.OutlinedTextFieldWithCaption
import com.hegocre.nextcloudpasswords.utils.network.isDeviceLocalAddress
import com.hegocre.nextcloudpasswords.utils.network.OkHttpRequest
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.UnknownHostException

@Composable
fun NCPLoginScreen(
    loginIntent: Intent,
    onLoginSuccess: () -> Unit,
    onLoginFailed: () -> Unit
) {
    NextcloudPasswordsTheme {
        Scaffold(
            topBar = {
                Spacer(
                    modifier = Modifier
                        .statusBarsPadding()
                        .fillMaxWidth()
                )
            },
            bottomBar = {
                Spacer(
                    modifier = Modifier
                        .statusBarsPadding()
                        .fillMaxWidth()
                )
            }
        ) { innerPadding ->
            LoginView(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
                loginIntent = loginIntent,
                onLoginSuccess = onLoginSuccess,
                onLoginFailed = onLoginFailed
            )
        }
    }
}

@Composable
fun LoginView(
    modifier: Modifier = Modifier,
    loginIntent: Intent,
    onLoginSuccess: () -> Unit,
    onLoginFailed: () -> Unit
) {
    val launchLoginWebView =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                if (result.data?.getBooleanExtra("loggedIn", false) == true) {
                    onLoginSuccess()
                }
            } else if (result.resultCode == Activity.RESULT_CANCELED) {
                if (result.data?.getBooleanExtra("loggedIn", false) == false) {
                    onLoginFailed()
                }
            }
        }

    //val (urlText, setUrlText) = rememberSaveable { mutableStateOf("") }
    val urlState = rememberTextFieldState()
    var errorText by rememberSaveable { mutableStateOf("") }
    val errorMessages = listOf(
        stringResource(R.string.error_url_cannot_be_empty),
        stringResource(R.string.error_url_must_start_https)
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.verticalScroll(rememberScrollState())
        ) {
            LoginCard(
                urlFieldState = urlState,
                errorText = errorText,
                onLoginButtonClick = {
                    when {
                        urlState.text.isBlank() -> {
                            errorText = errorMessages[0]
                        }

                        urlState.text.startsWith("http://") -> {
                            errorText = errorMessages[1]
                        }

                        else -> {
                            errorText = ""

                            if (!urlState.text.startsWith("https://"))
                                urlState.setTextAndPlaceCursorAtEnd(String.format("https://%s", urlState.text.toString()))

                            loginIntent.putExtra(
                                "login_url",
                                if (urlState.text.startsWith("https://"))
                                    urlState.text.toString() else "https://${urlState.text}"
                            )
                            launchLoginWebView.launch(loginIntent)
                        }
                    }
                }
            )

            Text(
                text = "v${stringResource(id = R.string.version_name)} (${stringResource(id = R.string.version_code)})",
                fontSize = 12.sp,
                color = LocalContentColor.current.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 4.dp)
            )
        }

    }
}

@Composable
fun LoginCard(
    urlFieldState: TextFieldState,
    errorText: String,
    onLoginButtonClick: () -> Unit
) {
    Card {
        Column(
            modifier = Modifier
                .padding(all = 20.dp)
        ) {
            Image(
                modifier = Modifier
                    .height(70.dp)
                    .width(70.dp)
                    .clip(CircleShape)
                    .align(Alignment.CenterHorizontally),
                painter = painterResource(id = R.drawable.app_icon),
                contentDescription = stringResource(id = R.string.app_name)
            )

            OutlinedTextFieldWithCaption(
                state = urlFieldState,
                modifier = Modifier
                    .padding(vertical = 8.dp),
                label = stringResource(id = R.string.login_server_url),
                captionText = "${stringResource(R.string.example)}: https://cloud.example.com/",
                errorText = errorText,
                onDone = onLoginButtonClick,
            )

            Button(
                modifier = Modifier.align(Alignment.End),
                onClick = onLoginButtonClick
            ) {
                Text(text = stringResource(R.string.action_login))
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun NCPWebLoginScreen(
    onLoginUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    url: String = ""
) {
    NextcloudPasswordsTheme {
        val context = LocalContext.current
        val coroutineScope = rememberCoroutineScope()

        var showTlsDialog by rememberSaveable { mutableStateOf(false) }

        var skipTlsValidation by rememberSaveable { mutableStateOf(false) }

        var showLocalNetworkAccessDialog by rememberSaveable { mutableStateOf(false) }

        var loginWebView by remember { mutableStateOf<WebView?>(null) }

        val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->
            if (isGranted) {
                loginWebView?.loadUrl(url)
            } else {
                context.findActivity()?.finish()
            }
        }

        val (title, setTitle) = rememberSaveable {
            mutableStateOf(url)
        }

        BackHandler(enabled = skipTlsValidation) {
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            val componentName = intent?.component
            val mainIntent = Intent.makeRestartActivityTask(componentName)
            context.startActivity(mainIntent)
            Runtime.getRuntime().exit(0)
        }

        val hostCache = remember { LruCache<String, Boolean>(100) }

        val webViewClient = remember(skipTlsValidation) {
            object : WebViewClient() {

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    if (Build.VERSION.SDK_INT < 37) return super.shouldInterceptRequest(view, request)

                    val host = request?.url?.host ?: return super.shouldInterceptRequest(view, request)

                    try {
                        var isLocal = hostCache.get(host)

                        if (isLocal == null) {
                            // Only resolve if not in cache
                            val ips = InetAddress.getAllByName(host)
                            isLocal = ips.any { it.isDeviceLocalAddress() || it.isLinkLocalAddress }
                            hostCache.put(host, isLocal)
                        }

                        if (isLocal && ContextCompat.checkSelfPermission(context, "android.permission.ACCESS_LOCAL_NETWORK") != PackageManager.PERMISSION_GRANTED) {
                            view?.post { showLocalNetworkAccessDialog = true }

                            val errorStream = ByteArrayInputStream(" ".toByteArray(Charsets.UTF_8))
                            return WebResourceResponse("text/plain", "UTF-8", 403, "FORBIDDEN", null, errorStream)
                        }
                    } catch (_: UnknownHostException) {
                        // Cache failures to avoid retrying bad domains
                        hostCache.put(host, false)
                    }

                    return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    request?.url.toString().let { url ->
                        setTitle(url)
                        if (url.startsWith("nc://")) {
                            //Login credentials captured, clear all login data
                            view?.clearCache(true)
                            view?.clearFormData()
                            view?.clearHistory()
                            view?.visibility = View.GONE
                            if (skipTlsValidation) {
                                PreferencesManager.getInstance(context)
                                    .setSkipCertificateValidation(true)
                            }
                            onLoginUrl(url)
                        } else view?.loadUrl(url, mapOf("OCS-APIREQUEST" to "true"))
                    }
                    return false
                }

                @SuppressLint("WebViewClientOnReceivedSslError")
                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?
                ) {
                    if (skipTlsValidation) {
                        handler?.proceed()
                    } else {
                        showTlsDialog = true
                        super.onReceivedSslError(view, handler, error)
                    }
                }

                override fun onReceivedClientCertRequest(view: WebView?, request: ClientCertRequest?) {
                    val alias = PreferencesManager.getInstance(context).getClientCertAlias()
                    if (alias != null) {
                        coroutineScope.launch(Dispatchers.IO) {
                            try {
                                val privateKey = KeyChain.getPrivateKey(context, alias)
                                val chain = KeyChain.getCertificateChain(context, alias)
                                if (privateKey != null && chain != null) {
                                    request?.proceed(privateKey, chain)
                                } else {
                                    PreferencesManager.getInstance(context).setClientCertAlias(null)
                                    request?.cancel()
                                }
                            } catch (_: Exception) {
                                PreferencesManager.getInstance(context).setClientCertAlias(null)
                                request?.cancel()
                            }
                        }
                    } else {
                        val activity = context.findActivity()
                        if (activity != null) {
                            KeyChain.choosePrivateKeyAlias(
                                activity,
                                { selectedAlias ->
                                    if (selectedAlias != null) {
                                        PreferencesManager.getInstance(context)
                                            .setClientCertAlias(selectedAlias)
                                        OkHttpRequest.getInstance()
                                            .initClient(context)

                                        coroutineScope.launch(Dispatchers.IO) {
                                            try {
                                                val privateKey =
                                                    KeyChain.getPrivateKey(context, selectedAlias)
                                                val chain = KeyChain.getCertificateChain(
                                                    context,
                                                    selectedAlias
                                                )
                                                request?.proceed(privateKey, chain)
                                            } catch (_: Exception) {
                                                PreferencesManager.getInstance(context)
                                                    .setClientCertAlias(null)
                                                request?.cancel()
                                            }
                                        }
                                    } else {
                                        request?.cancel()
                                    }
                                },
                                request?.keyTypes,
                                request?.principals,
                                request?.host,
                                request?.port ?: -1,
                                null
                            )
                        } else {
                            request?.cancel()
                        }
                    }
                }
            }
        }

        val (loadingProgress, setLoadingProgress) = remember { mutableIntStateOf(0) }

        Scaffold(
            modifier = modifier,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            maxLines = 1,
                            fontSize = 14.sp,
                            overflow = TextOverflow.Clip
                        )
                    },
                    windowInsets = WindowInsets.statusBars
                )
            },
            bottomBar = {
                Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            },
        ) { paddingValues ->
            Box(modifier = Modifier.padding(paddingValues)) {
                AndroidView(
                    factory = {
                        WebView(it).apply {
                            loginWebView = this

                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )

                            val webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    setLoadingProgress(newProgress)
                                    super.onProgressChanged(view, newProgress)
                                }
                            }

                            this.webChromeClient = webChromeClient

                            this.webViewClient = webViewClient

                            settings.domStorageEnabled = true
                            settings.javaScriptEnabled = true
                            settings.userAgentString = it.getString(R.string.app_name)

                            loadUrl(url, mapOf("OCS-APIREQUEST" to "true"))
                        }
                    },
                    update = {
                        it.webViewClient = webViewClient
                    },
                )
                if (loadingProgress < 100) {
                    LinearProgressIndicator(
                        progress = { (loadingProgress.toFloat() / 100) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (showTlsDialog) {
                AlertDialog(
                    onDismissRequest = { showTlsDialog = false },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                skipTlsValidation = true
                                showTlsDialog = false
                            }
                        ) {
                            Text(text = stringResource(id = android.R.string.ok))
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                showTlsDialog = false
                            }
                        ) {
                            Text(text = stringResource(id = android.R.string.cancel))
                        }
                    },
                    title = { Text(stringResource(id = R.string.dialog_invalid_certificate_title)) },
                    text = { Text(text = stringResource(id = R.string.dialog_invalid_certificate_text)) }
                )
            }

            if (showLocalNetworkAccessDialog) {
                AlertDialog(
                    onDismissRequest = {
                        showLocalNetworkAccessDialog = false
                        context.findActivity()?.finish()
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                                showLocalNetworkAccessDialog = false
                            }
                        ) {
                            Text(text = stringResource(id = R.string.grant_permission))
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                showLocalNetworkAccessDialog = false
                                context.findActivity()?.finish()
                            }
                        ) {
                            Text(text = stringResource(id = android.R.string.cancel))
                        }
                    },
                    title = { Text(stringResource(id = R.string.permission_required)) },
                    text = { Text(text = stringResource(id = R.string.dialog_local_network_permission_message)) }
                )
            }
        }
    }
}

@Preview(name = "Login card")
@Composable
fun PreviewCard() {
    NextcloudPasswordsTheme {
        LoginCard(rememberTextFieldState(), "") {}
    }
}

private fun Context.findActivity(): Activity? {
    var currentContext = this
    while (currentContext is android.content.ContextWrapper) {
        if (currentContext is Activity) {
            return currentContext
        }
        currentContext = currentContext.baseContext
    }
    return null
}
