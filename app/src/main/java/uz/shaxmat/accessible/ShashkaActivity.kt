package uz.shaxmat.accessible

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject

class ShashkaActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var onlineClient: OnlineClient

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SoundEffects.init(this)

        onlineClient = OnlineClient(
            onConnectionChanged = { connected, err ->
                val errArg = JSONObject.quote(err ?: "")
                evalJs("window.onShashkaConnection && window.onShashkaConnection($connected, $errArg)")
            },
            onRoomCreated = { code ->
                evalJs("window.onShashkaRoomCreated && window.onShashkaRoomCreated(${JSONObject.quote(code)})")
            },
            onGameStart = { _, color, tc ->
                val tcJson = JSONObject().apply {
                    put("clockEnabled", tc?.clockEnabled ?: true)
                    put("initialSeconds", tc?.initialSeconds ?: 600)
                    put("incrementEnabled", tc?.incrementEnabled ?: false)
                    put("incrementSeconds", tc?.incrementSeconds ?: 0)
                    put("incrementStartMove", tc?.incrementStartMove ?: 1)
                }.toString()
                val side = if (color == ChessEngine.WHITE) "white" else "black"
                evalJs("window.onShashkaGameStart && window.onShashkaGameStart(${JSONObject.quote(side)}, $tcJson)")
            },
            onOpponentMove = { _, _, _, _, _ -> },
            onOpponentResigned = {
                evalJs("window.onShashkaOpponentResigned && window.onShashkaOpponentResigned()")
            },
            onOpponentDisconnected = {
                evalJs("window.onShashkaOpponentDisconnected && window.onShashkaOpponentDisconnected()")
            },
            onError = { msg ->
                evalJs("window.onShashkaError && window.onShashkaError(${JSONObject.quote(msg)})")
            },
            onCustomOpponentMove = { customJson ->
                evalJs("window.onShashkaOpponentMove && window.onShashkaOpponentMove($customJson)")
            }
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF121417.toInt())
        }

        val backBtn = Button(this).apply {
            text = "⬅️ Shaxmat menyusiga qaytish"
            contentDescription = "Shaxmat menyusiga qaytish"
            setOnClickListener { finish() }
        }

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowFileAccessFromFileURLs = true
            settings.allowUniversalAccessFromFileURLs = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
            addJavascriptInterface(ShashkaJsBridge(), "AndroidShashka")
            loadUrl("file:///android_asset/shashka/index.html")
        }

        root.addView(backBtn)
        root.addView(webView)
        setContentView(root)
    }

    private fun evalJs(script: String) {
        runOnUiThread {
            webView.evaluateJavascript(script, null)
        }
    }

    inner class ShashkaJsBridge {
        @JavascriptInterface
        fun connect(url: String) {
            onlineClient.connect(url)
        }

        @JavascriptInterface
        fun disconnect() {
            onlineClient.disconnect()
        }

        @JavascriptInterface
        fun createRoom(tcJsonStr: String) {
            val obj = try { JSONObject(tcJsonStr) } catch (_: Exception) { JSONObject() }
            val tc = TimeConfig(
                clockEnabled = obj.optBoolean("clockEnabled", true),
                initialSeconds = obj.optInt("initialSeconds", 600),
                incrementEnabled = obj.optBoolean("incrementEnabled", false),
                incrementSeconds = obj.optInt("incrementSeconds", 0),
                incrementStartMove = obj.optInt("incrementStartMove", 1)
            )
            onlineClient.createRoom(tc)
        }

        @JavascriptInterface
        fun joinRoom(code: String) {
            onlineClient.joinRoom(code)
        }

        @JavascriptInterface
        fun sendMove(seqJson: String) {
            onlineClient.sendCustomMove(seqJson)
        }

        @JavascriptInterface
        fun sendResign() {
            onlineClient.sendResign()
        }

        @JavascriptInterface
        fun toggleMic() {
            runOnUiThread {
                if (ContextCompat.checkSelfPermission(this@ShashkaActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(this@ShashkaActivity, arrayOf(Manifest.permission.RECORD_AUDIO), 102)
                    return@runOnUiThread
                }
                val active = onlineClient.toggleMic()
                evalJs("window.onShashkaMicState && window.onShashkaMicState($active)")
            }
        }

        @JavascriptInterface
        fun playClockTick() {
            SoundEffects.playClockTick()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 102 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            val active = onlineClient.toggleMic()
            evalJs("window.onShashkaMicState && window.onShashkaMicState($active)")
        }
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        onlineClient.disconnect()
        webView.destroy()
        super.onDestroy()
    }
}
