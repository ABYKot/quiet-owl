package app.quietstream;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Reads a QR code with the camera. Pictures are checked on the phone and never kept. */
@SuppressWarnings("deprecation")
public class ScanActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {
    private Camera cam;
    private SurfaceView view;
    private FrameLayout root;
    private boolean surface, done;
    private int pw, ph;
    private final ExecutorService work = Executors.newSingleThreadExecutor();

    @Override protected void onCreate(Bundle b) {
        Ui.theme(this);
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        view = new SurfaceView(this);
        view.getHolder().addCallback(this);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        View box = new View(this);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setStroke(Ui.dp(this, 3), Ui.ACCENT);
        g.setCornerRadius(Ui.dp(this, 24));
        box.setBackground(g);
        root.addView(box, new FrameLayout.LayoutParams(Ui.dp(this, 240), Ui.dp(this, 240), Gravity.CENTER));
        TextView t = Ui.weight(Ui.text(this, "Point the camera at a QR code", 16, 0xFFFFFFFF), 500);
        t.setBackground(Ui.box(this, 0x99000000, 20));
        t.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10));
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tp.bottomMargin = Ui.dp(this, 72);
        root.addView(t, tp);
        ImageButton x = Ui.icon(this, R.drawable.ic_close, "Close scanner", new View.OnClickListener() { public void onClick(View v) { finish(); } });
        x.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
        x.setBackground(Ui.press(this, 0x99000000, 24));
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48), Gravity.TOP | Gravity.START);
        xp.setMargins(Ui.dp(this, 16), Ui.dp(this, 40), 0, 0);
        root.addView(x, xp);
        setContentView(root);
        if (checkSelfPermission("android.permission.CAMERA") != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{"android.permission.CAMERA"}, 1);
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) begin();
        else { Toast.makeText(this, "Allow the camera to scan a code", Toast.LENGTH_LONG).show(); finish(); }
    }

    @Override protected void onResume() { super.onResume(); begin(); }
    @Override protected void onPause() { super.onPause(); end(); }
    @Override protected void onDestroy() { work.shutdownNow(); super.onDestroy(); }
    public void surfaceCreated(SurfaceHolder h) { surface = true; begin(); }
    public void surfaceChanged(SurfaceHolder h, int f, int w, int z) { }
    public void surfaceDestroyed(SurfaceHolder h) { surface = false; end(); }

    private void begin() {
        if (cam != null || !surface || done || checkSelfPermission("android.permission.CAMERA") != PackageManager.PERMISSION_GRANTED) return;
        try {
            int id = 0;
            Camera.CameraInfo info = new Camera.CameraInfo();
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) { Camera.getCameraInfo(i, info); if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) { id = i; break; } }
            cam = Camera.open(id);
            int rot = getWindowManager().getDefaultDisplay().getRotation(), deg = rot == Surface.ROTATION_90 ? 90 : rot == Surface.ROTATION_180 ? 180 : rot == Surface.ROTATION_270 ? 270 : 0;
            int turn = info.facing == Camera.CameraInfo.CAMERA_FACING_BACK ? (info.orientation - deg + 360) % 360 : (360 - (info.orientation + deg) % 360) % 360;
            cam.setDisplayOrientation(turn);
            Camera.Parameters p = cam.getParameters();
            Camera.Size best = null;
            for (Camera.Size s : p.getSupportedPreviewSizes()) if (best == null || Math.abs(s.width * s.height - 1280 * 720) < Math.abs(best.width * best.height - 1280 * 720)) best = s;
            p.setPreviewSize(best.width, best.height);
            List<String> f = p.getSupportedFocusModes();
            if (f != null && f.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            cam.setParameters(p);
            pw = best.width;
            ph = best.height;
            // fill the screen without stretching
            boolean side = turn % 180 != 0;
            float w = side ? ph : pw, h = side ? pw : ph, k = Math.max(root.getWidth() / w, root.getHeight() / h);
            if (k > 0) view.setLayoutParams(new FrameLayout.LayoutParams((int) (w * k), (int) (h * k), Gravity.CENTER));
            cam.setPreviewDisplay(view.getHolder());
            cam.startPreview();
            cam.setOneShotPreviewCallback(this);
        } catch (Exception e) { end(); Toast.makeText(this, "The camera could not be opened", Toast.LENGTH_LONG).show(); finish(); }
    }

    private void end() {
        if (cam == null) return;
        try { cam.setOneShotPreviewCallback(null); cam.stopPreview(); } catch (RuntimeException e) { /* already stopped */ }
        cam.release();
        cam = null;
    }

    static String read(byte[] d, int w, int h) {
        PlanarYUVLuminanceSource s = new PlanarYUVLuminanceSource(d, w, h, 0, 0, w, h, false);
        for (int i = 0; i < 2; i++) try {
            return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(i == 0 ? s : s.invert())), Collections.singletonMap(DecodeHintType.TRY_HARDER, Boolean.TRUE)).getText();
        } catch (ReaderException e) { /* no code in this picture */ } catch (RuntimeException e) { /* damaged code */ }
        return null;
    }

    public void onPreviewFrame(final byte[] d, Camera c) {
        final int w = pw, h = ph;
        if (!work.isShutdown()) work.execute(new Runnable() { public void run() {
            final String s = read(d, w, h);
            runOnUiThread(new Runnable() { public void run() {
                if (done || isDestroyed()) return;
                if (s != null) { done = true; setResult(RESULT_OK, new Intent().putExtra("text", s)); finish(); }
                else if (cam != null) cam.setOneShotPreviewCallback(ScanActivity.this);
            } });
        } });
    }
}
