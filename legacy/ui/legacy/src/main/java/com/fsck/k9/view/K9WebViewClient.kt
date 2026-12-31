package com.fsck.k9.view

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Browser
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.fsck.k9.helper.ClipboardManager
import com.fsck.k9.mailstore.AttachmentResolver
import com.fsck.k9.ui.R
import com.fsck.k9.view.MessageWebView.OnPageFinishedListener
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import net.thunderbird.components.core.logging.Logger
import app.k9mail.core.ui.legacy.designsystem.atom.icon.Icons
import net.thunderbird.library.mail.safety.LinkChecker
import net.thunderbird.library.mail.safety.LinkWarning

private const val TAG = "K9WebViewClient"

/**
 * [WebViewClient] that intercepts requests for `cid:` URIs to load the respective body part.
 */
@Suppress("TooManyFunctions")
class K9WebViewClient(
    private val clipboardManager: ClipboardManager,
    private val attachmentResolver: AttachmentResolver?,
    private val onPageFinishedListener: OnPageFinishedListener?,
    private val messageHtml: String?,
    private val linkChecker: LinkChecker,
    private val logger: Logger,
) : WebViewClient() {

    @Deprecated("Deprecated in parent class")
    override fun shouldOverrideUrlLoading(webView: WebView, url: String): Boolean {
        return shouldOverrideUrlLoading(webView, Uri.parse(url))
    }

    override fun shouldOverrideUrlLoading(webView: WebView, request: WebResourceRequest): Boolean {
        return shouldOverrideUrlLoading(webView, request.url)
    }

    private fun shouldOverrideUrlLoading(webView: WebView, uri: Uri): Boolean {
        return when (uri.scheme) {
            CID_SCHEME -> {
                false
            }
            FILE_SCHEME -> {
                copyUrlToClipboard(webView.context, uri)
                true
            }
            else -> {
                checkAndOpenUrl(webView.context, uri)
                true
            }
        }
    }

    private fun copyUrlToClipboard(context: Context, uri: Uri) {
        val label = context.getString(R.string.webview_contextmenu_link_clipboard_label)
        clipboardManager.setText(label, uri.toString())
    }

    private fun checkAndOpenUrl(context: Context, uri: Uri) {
        val result = linkChecker.check(url = uri.toString(), messageHtml = messageHtml)
        val cleanedUri = Uri.parse(result.url)

        when (val warning = result.warning) {
            null -> openUrl(context, cleanedUri)
            else -> showLinkWarning(context, cleanedUri, warning)
        }
    }

    private fun showLinkWarning(context: Context, uri: Uri, warning: LinkWarning) {
        MaterialAlertDialogBuilder(context)
            .setIcon(Icons.Outlined.Warning)
            .setTitle(R.string.link_warning_title)
            .setMessage(warning.toText(context))
            .setPositiveButton(R.string.link_warning_open_action) { _, _ -> openUrl(context, uri) }
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.webview_contextmenu_link_copy_action) { _, _ ->
                copyUrlToClipboard(context, uri)
            }
            .show()
    }

    private fun LinkWarning.toText(context: Context): String = when (this) {
        is LinkWarning.DifferentHost -> {
            context.getString(R.string.link_warning_different_host, shownHost, actualHost)
        }

        is LinkWarning.HiddenHost -> context.getString(R.string.link_warning_hidden_host, actualHost)
        is LinkWarning.LookAlikeHost -> context.getString(R.string.link_warning_look_alike_host, actualHost)
        is LinkWarning.IpAddress -> context.getString(R.string.link_warning_ip_address, actualHost)
    }

    private fun openUrl(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            putExtra(Browser.EXTRA_APPLICATION_ID, context.packageName)
            putExtra(Browser.EXTRA_CREATE_NEW_TAB, true)

            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
        }

        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            logger.debug(tag = TAG, throwable = e) { "Couldn't find an app for a link with scheme: ${uri.scheme}" }
            Toast.makeText(context, R.string.error_activity_not_found, Toast.LENGTH_LONG).show()
        }
    }

    override fun shouldInterceptRequest(webView: WebView, request: WebResourceRequest): WebResourceResponse? {
        val uri = request.url

        return if (uri.scheme == CID_SCHEME) {
            handleCidUri(uri, webView)
        } else {
            RESULT_DO_NOT_INTERCEPT
        }
    }

    private fun handleCidUri(uri: Uri, webView: WebView): WebResourceResponse {
        val attachmentUri = getAttachmentUriFromCidUri(uri) ?: return RESULT_DUMMY_RESPONSE

        val context = webView.context
        val contentResolver = context.contentResolver

        @Suppress("TooGenericExceptionCaught")
        return try {
            val mimeType = contentResolver.getType(attachmentUri)
            val inputStream = contentResolver.openInputStream(attachmentUri)

            WebResourceResponse(mimeType, null, inputStream).apply {
                addCacheControlHeader()
            }
        } catch (e: Exception) {
            logger.error(tag = TAG, throwable = e) { "Error while intercepting URI: $uri" }
            RESULT_DUMMY_RESPONSE
        }
    }

    private fun getAttachmentUriFromCidUri(uri: Uri): Uri? {
        return uri.schemeSpecificPart
            ?.let { cid -> attachmentResolver?.getAttachmentUriForContentId(cid) }
    }

    private fun WebResourceResponse.addCacheControlHeader() {
        responseHeaders = mapOf("Cache-Control" to "no-store")
    }

    override fun onPageFinished(view: WebView, url: String) {
        super.onPageFinished(view, url)

        onPageFinishedListener?.onPageFinished()
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        super.onReceivedError(view, request, error)
        if (request.isForMainFrame) {
            logger.debug(tag = TAG) {
                "Message WebView load error: ${error.errorCode} ${error.description} "
            }
        }
    }

    companion object {
        private const val CID_SCHEME = "cid"
        private const val FILE_SCHEME = "file"

        private val RESULT_DO_NOT_INTERCEPT: WebResourceResponse? = null
        private val RESULT_DUMMY_RESPONSE = WebResourceResponse(null, null, null)
    }
}
