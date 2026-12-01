package com.prarambha.hisabsathi.presentation.ui.features.irdprize

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prarambha.hisabsathi.domain.irdprize.IrdPortal
import com.prarambha.hisabsathi.domain.irdprize.IrdPrizeRules
import com.prarambha.hisabsathi.presentation.ui.theme.Spacing
import kotlinx.coroutines.delay

/**
 * The official portal (prize.ird.gov.np) inside the app, with the bill's details filled in.
 *
 * The user completes the Cloudflare check and taps the portal's Submit button; the app then
 * reads the coupon back from the portal's own saved history. Navigation is locked to the
 * portal host; any other link opens in the browser.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun IrdPortalScreen(
    onNavigateBack: () -> Unit,
    viewModel: IrdPortalViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    var webView by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it, withDismissAction = true)
            viewModel.clearMessage()
        }
    }

    fun fillForm(force: Boolean) {
        val script = viewModel.fillScript(force) ?: return
        webView?.evaluateJavascript(script) { viewModel.onFillStatus(it) }
    }

    fun openInBrowser() {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(IrdPrizeRules.PORTAL_URL)))
        } catch (e: Exception) {
            viewModel.showMessage("No browser found")
        }
    }

    // The bill loads from the database while the page loads; fill as soon as both are there.
    // The script is idempotent, and onPageFinished injects it again after a reload.
    LaunchedEffect(webView, state.bill?.id) {
        if (webView != null && state.bill != null) fillForm(force = false)
    }

    // Once enrolled, stop filling so a re-opened form can't be submitted twice.
    LaunchedEffect(webView, state.enrolledCoupon) {
        if (!state.claimMode && state.enrolledCoupon != null) webView?.evaluateJavascript(IrdPortal.STOP_FILL_SCRIPT, null)
    }

    // The claim form is filled whenever the user opens it, so keep reading what was filled.
    // After the user submits, the portal stores the enrollment (with its coupon) locally.
    LaunchedEffect(webView, state.bill?.id) {
        val view = webView ?: return@LaunchedEffect
        if (state.bill == null) return@LaunchedEffect
        while (true) {
            delay(2_500)
            view.evaluateJavascript(IrdPortal.FILL_STATUS_SCRIPT) { viewModel.onFillStatus(it) }
            if (viewModel.waitingForEnrollment) {
                view.evaluateJavascript(IrdPortal.readHistoryScript) { viewModel.onPortalHistory(it) }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                stopLoading()
                destroy()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.claimMode) "Claim prize" else "Enroll bill") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { webView?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload")
                    }
                    IconButton(onClick = ::openInBrowser) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open in browser")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    val coupon = state.enrolledCoupon
                    when {
                        state.bill == null -> Text(
                            "Official IRD portal. Hisab Sathi fills nothing here without a bill.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        !state.claimMode && coupon != null -> {
                            Text(
                                "Enrolled. Coupon $coupon",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                if (state.dateDiffers) {
                                    "Saved with the date the portal recorded. Keep the original bill to claim."
                                } else {
                                    "Keep the original bill: winners must show it to claim."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        state.claimMode && state.fillStatus == null -> Text(
                            "In the portal, open the Winner list, find coupon ${state.bill?.couponNumber.orEmpty()} " +
                                "and tap Claim. Hisab Sathi fills the claim form as soon as it opens.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        state.claimMode -> Text(
                            "Your coupon, PAN, amount and details are filled in. Choose the bill photo " +
                                "in the form (Hisab Sathi offers the saved one), add your bank details, " +
                                "complete the check and tap Submit.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        else -> {
                            val dateLabel = "${state.bsDate ?: "?"} BS (${state.adDate} AD)"
                            Text(
                                when {
                                    state.fillStatus?.dateSet == true ->
                                        "Bill date set to $dateLabel. Check it matches the bill."
                                    state.fillStatus?.dateManual == true ->
                                        "Set the bill date yourself: $dateLabel. The portal's date " +
                                            "picker shows today until you change it."
                                    else -> "Bill date: $dateLabel. Set it in the portal's date picker " +
                                        "if it doesn't show this date."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (state.fillStatus?.dateManual == true) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                            Text(
                                "Check every field, complete the check, then tap Submit. The coupon is " +
                                    "saved here automatically.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (state.bill != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            TextButton(onClick = { fillForm(force = true) }) { Text("Fill again") }
                            TextButton(onClick = {
                                val b = state.bill ?: return@TextButton
                                clipboard.setText(
                                    AnnotatedString(
                                        IrdPrizeRules.copyText(b.sellerName, b.sellerPan, b.billNumber, b.amount, b.purchaseDate)
                                    )
                                )
                                viewModel.showMessage("Bill details copied")
                            }) { Text("Copy details") }
                        }
                    }
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (!request.isForMainFrame) return false
                                val url = request.url
                                if (url.scheme == "https" && url.host == IrdPrizeRules.PORTAL_HOST) return false
                                // Anything else leaves the portal: hand it to the browser.
                                try {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, url))
                                } catch (e: Exception) {
                                    viewModel.showMessage("No app can open that link")
                                }
                                return true
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                viewModel.onPageStarted()
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                if (Uri.parse(url ?: "").host == IrdPrizeRules.PORTAL_HOST) {
                                    viewModel.fillScript()?.let { script ->
                                        view.evaluateJavascript(script) { viewModel.onFillStatus(it) }
                                    }
                                }
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onShowFileChooser(
                                view: WebView,
                                filePathCallback: ValueCallback<Array<Uri>>,
                                fileChooserParams: FileChooserParams
                            ): Boolean {
                                val uri = viewModel.photoUri()
                                if (uri != null) {
                                    filePathCallback.onReceiveValue(arrayOf(uri))
                                } else {
                                    filePathCallback.onReceiveValue(null)
                                    viewModel.showMessage("Add a photo to this bill in Bill Prize first")
                                }
                                return true
                            }
                        }
                        loadUrl(IrdPrizeRules.PORTAL_URL)
                        webView = this
                    }
                }
            )
        }
    }
}
