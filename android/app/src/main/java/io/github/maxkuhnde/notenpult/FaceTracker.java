package io.github.maxkuhnde.notenpult;

import android.graphics.ImageFormat;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.graphics.YuvImage;
import android.hardware.Camera;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceContour;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * Turning pages by face, natively (2.5): the front camera (android.hardware.Camera – works from Android 5 on) and
 * Google ML Kit face detection, bundled in the APK – no network, no picture leaves the device.
 *
 * The page's own detection (MediaPipe as WebAssembly in the WebView) needed more than 500 MB while loading in an
 * old Chromium and took down the Galaxy Tab S2. ML Kit runs as native code and only looks at a small preview.
 *
 * For every picture the page gets the same numbers face.js computes from MediaPipe:
 * { yaw (degrees, + = head turned to the person's right), jaw (0–1), blinkL, blinkR (0–1) } or null (no face);
 * numbers that are not needed for the chosen gesture are left out (null). All camera work runs on its own thread.
 */
final class FaceTracker {
    private static final String TAG = "NotenpultFace";

    /** What the tracker reports to the page (MainActivity forwards it as JavaScript). */
    interface Listener {
        void onStatus(String text, boolean ok);

        void onFrame(JSONObject features, long costMs);

        void onPreview(String jpegDataUrl, int rotation);
    }

    private final Listener listener;
    private final RotationSource rotationSource;
    private final HandlerThread thread;
    private final Handler handler; // everything with the camera happens here, one after the other
    private Camera camera;
    private SurfaceTexture texture;
    private FaceDetector detector;
    private boolean busy;
    private long lastFrame;
    private long lastPreview;
    private int width;
    private int height;
    private boolean front;
    private int cameraOrientation;

    // options from the page
    private volatile String gesture = "head";
    private volatile boolean preview;
    private volatile long intervalMs = 125;
    private volatile boolean wanted; // the page wants the camera (kept while the app is in the background)

    /** The display's rotation in degrees (0, 90, 180, 270) – changes when the tablet is turned. */
    interface RotationSource {
        int degrees();
    }

    FaceTracker(Listener listener, RotationSource rotationSource) {
        this.listener = listener;
        this.rotationSource = rotationSource;
        thread = new HandlerThread("NotenpultFace");
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    /** Starts (or restarts with new options) – options JSON: { gesture, preview, intervalMs }. */
    synchronized void start(String optionsJson) {
        try {
            JSONObject o = new JSONObject(optionsJson == null ? "{}" : optionsJson);
            gesture = o.optString("gesture", "head");
            preview = o.optBoolean("preview", false);
            intervalMs = Math.max(60, Math.min(1000, o.optLong("intervalMs", 125)));
        } catch (JSONException e) {
            Log.w(TAG, "options", e);
        }
        wanted = true;
        handler.post(() -> {
            closeCamera();
            openCamera();
        });
    }

    /** The page does not need the camera any more. */
    synchronized void stop() {
        wanted = false;
        handler.post(this::closeCamera);
    }

    /** App in the background: give the camera back to the system … */
    void suspend() {
        handler.post(this::closeCamera);
    }

    /** … and take it again when the app comes back, if the page still wants it. */
    void resume() {
        handler.post(() -> {
            if (wanted && camera == null) openCamera();
        });
    }

    /** The app ends. */
    void destroy() {
        wanted = false;
        handler.post(() -> {
            closeCamera();
            thread.quitSafely();
        });
    }

    // ---------- camera (all on the camera thread) ----------

    private void openCamera() {
        final Handler h = handler;
        try {
            int id = -1;
            Camera.CameraInfo info = new Camera.CameraInfo();
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, info);
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
                    id = i;
                    break;
                }
            }
            if (id < 0) {
                if (Camera.getNumberOfCameras() == 0) {
                    listener.onStatus("Keine Kamera gefunden. (Fehler NP-K01)", false);
                    return;
                }
                id = 0; // no front camera: better the one there is
                Camera.getCameraInfo(id, info);
            }
            front = info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT;
            cameraOrientation = info.orientation;
            camera = Camera.open(id);
            Camera.Parameters p = camera.getParameters();
            Camera.Size size = pickSize(p.getSupportedPreviewSizes());
            width = size.width;
            height = size.height;
            p.setPreviewSize(width, height);
            p.setPreviewFormat(ImageFormat.NV21);
            int[] fps = pickFps(p.getSupportedPreviewFpsRange());
            if (fps != null) p.setPreviewFpsRange(fps[0], fps[1]);
            camera.setParameters(p);
            texture = new SurfaceTexture(42); // no preview on screen; the frames come through the callback
            camera.setPreviewTexture(texture);
            int bytes = width * height * ImageFormat.getBitsPerPixel(ImageFormat.NV21) / 8;
            for (int i = 0; i < 3; i++) camera.addCallbackBuffer(new byte[bytes]);
            camera.setPreviewCallbackWithBuffer((data, cam) -> onPicture(data, cam, h));
            detector = FaceDetection.getClient(optionsFor(gesture));
            camera.startPreview();
            listener.onStatus("Aktiv", true);
        } catch (Exception e) {
            Log.w(TAG, "camera", e);
            closeCamera();
            listener.onStatus("Kamera nicht verfügbar – vielleicht benutzt sie gerade eine andere App. (" + e.getMessage() + ") (Fehler NP-K03)", false);
        }
    }

    private void closeCamera() {
        if (camera != null) {
            try {
                camera.setPreviewCallbackWithBuffer(null);
                camera.stopPreview();
            } catch (RuntimeException ignored) {
                // already gone
            }
            camera.release();
            camera = null;
        }
        if (texture != null) {
            texture.release();
            texture = null;
        }
        if (detector != null) {
            detector.close();
            detector = null;
        }
        busy = false;
    }

    /** Small is enough (and fast): the preview size closest to 480 × 360, at least 320 wide. */
    private static Camera.Size pickSize(List<Camera.Size> sizes) {
        Camera.Size best = sizes.get(0);
        long bestScore = Long.MAX_VALUE;
        for (Camera.Size s : sizes) {
            if (s.width < 320) continue;
            long score = Math.abs((long) s.width * s.height - 480L * 360L);
            if (score < bestScore) {
                bestScore = score;
                best = s;
            }
        }
        return best;
    }

    /** The calmest frame rate that still reaches 15 per second (less work for the camera). */
    private static int[] pickFps(List<int[]> ranges) {
        if (ranges == null) return null;
        int[] best = null;
        for (int[] r : ranges) {
            if (r[Camera.Parameters.PREVIEW_FPS_MAX_INDEX] < 15000) continue;
            if (best == null || r[Camera.Parameters.PREVIEW_FPS_MAX_INDEX] < best[Camera.Parameters.PREVIEW_FPS_MAX_INDEX]) best = r;
        }
        return best;
    }

    /** Only what the gesture needs: eyes for "wink", the lips for "mouth"; the head turn always comes along. */
    private static FaceDetectorOptions optionsFor(String gesture) {
        return new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode("wink".equals(gesture)
                        ? FaceDetectorOptions.CLASSIFICATION_MODE_ALL : FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setContourMode("mouth".equals(gesture)
                        ? FaceDetectorOptions.CONTOUR_MODE_ALL : FaceDetectorOptions.CONTOUR_MODE_NONE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setMinFaceSize(0.2f)
                .build();
    }

    /** How far the picture has to be turned to stand upright (the same as Google's CameraSource does it). */
    private int rotation() {
        int display = rotationSource.degrees();
        return front ? (cameraOrientation + display) % 360 : (cameraOrientation - display + 360) % 360;
    }

    /** Runs on the camera thread for every picture; at most one in work, at most one every intervalMs. */
    private void onPicture(byte[] data, Camera cam, Handler h) {
        long now = SystemClock.elapsedRealtime();
        if (busy || detector == null || now - lastFrame < intervalMs) {
            cam.addCallbackBuffer(data);
            return;
        }
        busy = true;
        lastFrame = now;
        final int rot = rotation();
        if (preview && now - lastPreview > 400) {
            lastPreview = now;
            sendPreview(data, rot);
        }
        final long t0 = SystemClock.elapsedRealtime();
        final FaceDetector d = detector;
        Executor onThread = h::post;
        InputImage image = InputImage.fromByteArray(data, width, height, rot, InputImage.IMAGE_FORMAT_NV21);
        d.process(image)
                .addOnSuccessListener(onThread, faces -> {
                    listener.onFrame(featuresOf(faces), SystemClock.elapsedRealtime() - t0);
                })
                .addOnFailureListener(onThread, e -> Log.w(TAG, "detect", e))
                .addOnCompleteListener(onThread, task -> {
                    busy = false;
                    if (camera == cam) cam.addCallbackBuffer(data);
                });
    }

    private void sendPreview(byte[] nv21, int rot) {
        try {
            YuvImage yuv = new YuvImage(nv21, ImageFormat.NV21, width, height, null);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            yuv.compressToJpeg(new Rect(0, 0, width, height), 50, out);
            listener.onPreview("data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP), rot);
        } catch (RuntimeException e) {
            Log.w(TAG, "preview", e);
        }
    }

    /** The largest face → the numbers face.js uses (MediaPipe's scale: 0 … 1, degrees). */
    private JSONObject featuresOf(List<Face> faces) {
        Face face = null;
        for (Face f : faces) {
            if (face == null || area(f.getBoundingBox()) > area(face.getBoundingBox())) face = f;
        }
        if (face == null) return null;
        try {
            JSONObject o = new JSONObject();
            // ML Kit: + = looking to the right of the camera, i.e. the person's left on the raw front picture
            o.put("yaw", Math.round(-face.getHeadEulerAngleY() * 10) / 10.0);
            Float l = face.getLeftEyeOpenProbability();
            Float r = face.getRightEyeOpenProbability();
            if (l != null) o.put("blinkL", round2(1 - l));
            if (r != null) o.put("blinkR", round2(1 - r));
            Double jaw = jawOf(face);
            if (jaw != null) o.put("jaw", jaw);
            return o;
        } catch (JSONException e) {
            return null;
        }
    }

    /** Mouth open: gap between the lips in the middle, against the face height (≈ 0 closed, 1 wide open). */
    private static Double jawOf(Face face) {
        FaceContour upper = face.getContour(FaceContour.UPPER_LIP_BOTTOM);
        FaceContour lower = face.getContour(FaceContour.LOWER_LIP_TOP);
        if (upper == null || lower == null || upper.getPoints().isEmpty() || lower.getPoints().isEmpty()) return null;
        PointF a = upper.getPoints().get(upper.getPoints().size() / 2);
        PointF b = lower.getPoints().get(lower.getPoints().size() / 2);
        int h = Math.max(1, face.getBoundingBox().height());
        double gap = Math.hypot(a.x - b.x, a.y - b.y) / h;
        return round2(Math.min(1, gap * 5));
    }

    private static long area(Rect r) {
        return (long) r.width() * r.height();
    }

    private static double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
