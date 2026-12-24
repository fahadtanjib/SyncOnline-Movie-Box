package com.example.synconlinemoviebox

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import android.view.Gravity
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var homeButton: Button

    private val homeUrl = "http://bokasoka.net/"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
        }
        webView = WebView(this)

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((8 * resources.displayMetrics.density).toInt(), 0, (8 * resources.displayMetrics.density).toInt(), 0)
        }
        homeButton = Button(this).apply {
            text = "⌂  Home"
            isAllCaps = false
            setOnClickListener {
                webView.stopLoading()
                webView.loadUrl(homeUrl)
            }
        }
        toolbar.addView(homeButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        container.addView(toolbar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        container.addView(
            progressBar,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (3 * resources.displayMetrics.density).toInt()
            )
        )
        container.addView(
            webView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        setContentView(container)

        configureWebView()

        if (savedInstanceState == null) {
            webView.loadUrl(homeUrl)
        } else {
            webView.restoreState(savedInstanceState)
        }
    }

    @Suppress("SetJavaScriptEnabled")
    private fun configureWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(false)
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowFileAccess = false
            allowContentAccess = true
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.addJavascriptInterface(VideoBridge(), "AndroidMovie")
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.visibility = if (newProgress >= 100) android.view.View.GONE else android.view.View.VISIBLE
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                return handleNavigation(uri)
            }

            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url.isNullOrBlank()) return false
                val uri = Uri.parse(url)
                return handleNavigation(uri)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectMovieClickHandler()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    Toast.makeText(
                        this@MainActivity,
                        "Page could not be loaded. Check your connection and reload.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        webView.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            downloadFile(url, userAgent, contentDisposition, mimeType)
        })
    }

    private fun handleNavigation(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        when (scheme) {
            "http", "https" -> {
                val path = uri.path?.lowercase().orEmpty()
                val videoExtensions = listOf(".mp4", ".mkv", ".avi", ".mov", ".webm", ".m4v")
                if (videoExtensions.any { path.endsWith(it) }) {
                    showVideoActions(uri)
                    return true
                }
                return false
            }
            "ftp", "ftps" -> {
                openFtpLink(uri)
                return true
            }
            "mailto", "tel", "intent" -> {
                openExternal(uri, null)
                return true
            }
            else -> {
                openExternal(uri, null)
                return true
            }
        }
    }

    private fun injectMovieClickHandler() {
        val script = """
            (function() {
              if (window.__androidMovieClickHandlerInstalled) return;
              window.__androidMovieClickHandlerInstalled = true;
              document.addEventListener('click', function(event) {
                var node = event.target;
                var anchor = node && node.closest ? node.closest('a[href]') : null;
                if (!anchor) return;
                var href = anchor.href || '';
                if (/\\.(mp4|mkv|avi|mov|webm|m4v)(?:$|[?#])/i.test(href)) {
                  event.preventDefault();
                  event.stopPropagation();
                  if (event.stopImmediatePropagation) event.stopImmediatePropagation();
                  window.AndroidMovie.openVideo(href);
                }
              }, true);
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    inner class VideoBridge {
        @JavascriptInterface
        fun openVideo(url: String) {
            runOnUiThread {
                try {
                    showVideoActions(Uri.parse(url))
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Invalid movie link.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showVideoActions(uri: Uri) {
        val fileName = URLUtil.guessFileName(uri.toString(), null, "video/*")
        AlertDialog.Builder(this)
            .setTitle(fileName)
            .setItems(arrayOf("Play video", "Download video")) { _, which ->
                when (which) {
                    0 -> openExternal(uri, "video/*")
                    1 -> downloadVideo(uri)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun downloadVideo(uri: Uri) {
        try {
            val fileName = URLUtil.guessFileName(uri.toString(), null, "video/*")
            val request = DownloadManager.Request(uri).apply {
                setMimeType("video/*")
                addRequestHeader("User-Agent", webView.settings.userAgentString)
                CookieManager.getInstance().getCookie(uri.toString())?.let {
                    addRequestHeader("Cookie", it)
                }
                setTitle(fileName)
                setDescription("Downloading movie")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }
            val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            Toast.makeText(this, "Download started. Check your notifications.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not start download: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private fun openFtpLink(uri: Uri) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, uri)
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            AlertDialog.Builder(this)
                .setTitle("FTP link")
                .setMessage(
                    "Android WebView cannot display FTP links directly, and no compatible FTP app was found. " +
                        "Install an FTP client or ask the server to provide an HTTP/HTTPS link."
                )
                .setPositiveButton("OK", null)
                .show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open this FTP link.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openExternal(uri: Uri, mimeType: String?) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                if (mimeType != null) setDataAndType(uri, mimeType)
            }
            startActivity(Intent.createChooser(intent, "Open with"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No compatible app found to open this link.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open this link.", Toast.LENGTH_LONG).show()
        }
    }

    private fun downloadFile(url: String, userAgent: String, contentDisposition: String, mimeType: String) {
        try {
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                addRequestHeader("User-Agent", userAgent)
                CookieManager.getInstance().getCookie(url)?.let {
                    addRequestHeader("Cookie", it)
                }
                setTitle(URLUtil.guessFileName(url, contentDisposition, mimeType))
                setDescription("Downloading file")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    URLUtil.guessFileName(url, contentDisposition, mimeType)
                )
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }
            val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            Toast.makeText(this, "Download started. Check your notifications.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not start download: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.removeAllViews()
            webView.destroy()
        }
        super.onDestroy()
    }
}
