package com.limelight;

import android.app.Activity;
import android.net.Uri;
import android.net.http.SslCertificate;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.net.URI;

/**
 * The game the PC shares on the Wi-Fi (Cartouche Studio's live preview), full screen in the app, with no
 * certificate warning: the PC's certificate is self-signed, and this screen accepts it by its SHA-256
 * fingerprint, which the account gave Cartouche (LanPreviewPin). Same mechanics as the Xbox app's pinned
 * Preview view. The WebView here has no channel to Cartouche, and no other screen of the app takes the
 * exception. Back closes it: Cartouche is under it, on the Studio.
 *
 * Neither the key (in the address) nor the address is ever logged.
 */
public class LanPreviewActivity extends Activity {
    static final String EXTRA_URL = "url";
    static final String EXTRA_FINGERPRINT = "fingerprint";

    /** Who hears of this screen (Cartouche's page: the lanPreview event). One screen at a time. */
    interface Listener {
        void onLanPreview(String kind, String detail);
    }

    private static volatile Listener listener;
    private static volatile LanPreviewActivity current;

    static void listen(Listener next) {
        listener = next;
    }

    /** Closes the screen on the page's request (lanPreviewClose). */
    static void closeCurrent() {
        LanPreviewActivity open = current;
        if (open != null) {
            open.runOnUiThread(open::finish);
        }
    }

    private static void tell(String kind, String detail) {
        Listener heard = listener;
        if (heard != null) {
            heard.onLanPreview(kind, detail);
        }
    }

    private WebView web;
    private URI address;
    private String pinned;
    private boolean failed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String url = getIntent().getStringExtra(EXTRA_URL);
        address = LanPreviewPin.address(url);
        pinned = LanPreviewPin.fingerprint(getIntent().getStringExtra(EXTRA_FINGERPRINT));
        if (address == null || pinned == null) {
            finish();
            return;
        }
        // Another one still open: replaced.
        LanPreviewActivity previous = current;
        if (previous != null && previous != this) {
            previous.finish();
        }
        current = this;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        web = new WebView(this);
        web.setBackgroundColor(0xFF000000);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        // The PC's cookie (HttpOnly; Secure; SameSite=Strict) is the page's own; nothing third-party.
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // Nothing leaves the PC's address.
                return !LanPreviewPin.sameOrigin(address, request.getUrl().toString());
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                if (LanPreviewPin.accepts(pinned, address, error.getUrl(), der(error.getCertificate()))) {
                    handler.proceed();
                } else {
                    handler.cancel();
                    if (!failed) {
                        failed = true;
                        tell("error", "certificate does not match");
                    }
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && !failed) {
                    failed = true;
                    tell("error", "network: " + error.getDescription());
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (!failed) {
                    tell("load", null);
                }
            }
        });
        setContentView(web);
        immersive();
        web.loadUrl(address.toString());
    }

    /** The certificate's DER: API 29+ gives it, before that the saved state carries it. */
    @SuppressWarnings("deprecation")
    static byte[] der(SslCertificate certificate) {
        if (certificate == null) {
            return null;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                java.security.cert.X509Certificate x509 = certificate.getX509Certificate();
                return x509 != null ? x509.getEncoded() : null;
            }
            Bundle state = SslCertificate.saveState(certificate);
            return state != null ? state.getByteArray("x509-certificate") : null;
        } catch (Exception e) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private void immersive() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.systemBars());
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            immersive();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) {
            web.onPause();
        }
    }

    /** Back closes the preview and returns to the Studio (never back through the game's own history). */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (current == this) {
            current = null;
            tell("close", null);
        }
        if (web != null) {
            // The exception dies with the screen: no other page remembers it.
            web.clearSslPreferences();
            web.destroy();
        }
    }
}
