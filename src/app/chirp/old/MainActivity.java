package app.chirp.old;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RoundRectShape;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Editable;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {

    private interface Work {
        void run() throws Exception;
    }

    private interface PhotoCb {
        void onPhoto(byte[] jpg);
    }

    private Runnable backAction;
    private final Runnable toFeed = new Runnable() {
        public void run() {
            showFeed();
        }
    };

    // Purple-blue theme (0.7): deep purple at the top fading to blue.
    // All colors/APIs here exist since early Android, so minSdk 8 is safe.
    private static final int THEME_PURPLE_TOP = 0xFF4C1D95;
    private static final int THEME_BLUE_BOTTOM = 0xFF1D4ED8;
    private static final int THEME_BUTTON = 0xFF7C3AED;
    private static final int THEME_BUTTON_PRESSED = 0xFF6D28D9;
    private static final int THEME_TEXT = 0xFFFFFFFF;
    private static final int THEME_TEXT_ACCENT = 0xFFDDD6FE;
    private static final int THEME_TEXT_MUTED = 0xFFB4A8F0;
    private static final int THEME_FIELD_BG = 0xFFEDE9FE;
    private static final int THEME_FIELD_TEXT = 0xFF1E1B4B;
    private static final int THEME_CARD_BG = 0xFF312E81;
    private static final int THEME_CARD_BORDER = 0xFF4338CA;
    private static final int THEME_BADGE = 0xFF60A5FA;
    private static final int THEME_LIKE_ACTIVE = 0xFFEF4444;
    private static final int[] AVATAR_COLORS = {
        0xFF7C3AED, 0xFF2563EB, 0xFF6D28D9, 0xFF1D4ED8, 0xFF5B21B6, 0xFF3730A3,
        0xFF9333EA, 0xFF2563EB, 0xFFDB2777, 0xFF0891B2, 0xFF65A30D, 0xFFEA580C
    };

    // The app owner's account gets the blue verified checkmark.
    private static final String VERIFIED_NAME = "mrmaqex_founder";

    private static final int REQ_POST_PHOTO = 1;
    private static final int REQ_AVATAR_PHOTO = 2;

    private TextView feedStatus;
    private LinearLayout feedPostsCol;
    private Button feedPhotoBtn;
    private ImageView feedPhotoPreview;
    private byte[] pendingPostPhoto;
    private int feedTab = 0; // 0 = All, 1 = Following, 2 = Guests
    private PhotoCb pendingPhotoCb;
    private final HashMap<String, Bitmap> imgCache = new HashMap<String, Bitmap>();
    private FrameLayout feedFrame;
    private LinearLayout drawerPanel;
    private View drawerScrim;
    private boolean drawerOpen;
    private float drawerDownX = -1;

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (feedFrame != null && drawerPanel != null && feedFrame.isShown()) {
            int width = getResources().getDisplayMetrics().widthPixels;
            if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                drawerDownX = ev.getX();
            } else if (ev.getAction() == MotionEvent.ACTION_MOVE && drawerDownX >= 0) {
                float dx = ev.getX() - drawerDownX;
                if (!drawerOpen && drawerDownX > width - dip(36) && dx < -dip(70)) {
                    openDrawer();
                    drawerDownX = -1;
                    return true;
                }
                if (drawerOpen && dx > dip(70)) {
                    closeDrawer();
                    drawerDownX = -1;
                    return true;
                }
            } else if (ev.getAction() == MotionEvent.ACTION_UP
                    || ev.getAction() == MotionEvent.ACTION_CANCEL) {
                drawerDownX = -1;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private void openDrawer() {
        if (drawerPanel != null) {
            drawerPanel.setVisibility(View.VISIBLE);
            drawerPanel.bringToFront();
        }
        if (drawerScrim != null) {
            drawerScrim.setVisibility(View.VISIBLE);
        }
        drawerOpen = true;
    }

    private void closeDrawer() {
        if (drawerPanel != null) {
            drawerPanel.setVisibility(View.GONE);
        }
        if (drawerScrim != null) {
            drawerScrim.setVisibility(View.GONE);
        }
        drawerOpen = false;
    }

    private GradientDrawable themeBackground() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { THEME_PURPLE_TOP, THEME_BLUE_BOTTOM });
        return g;
    }

    private GradientDrawable cardBackground() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(THEME_CARD_BG);
        g.setCornerRadius(dip(12));
        g.setStroke(dip(1), THEME_CARD_BORDER);
        return g;
    }

    private GradientDrawable buttonBackground(int normalColor, int pressedColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(normalColor);
        g.setCornerRadius(dip(8));
        return g;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Api.init(this);
        if (Api.accessToken != null) {
            showFeed();
        } else {
            showLogin();
        }
    }

    @Override
    public void onBackPressed() {
        if (backAction != null) {
            Runnable b = backAction;
            backAction = null;
            b.run();
        } else {
            super.onBackPressed();
        }
    }

    // ---------- small helpers ----------

    private void go(View v, Runnable back) {
        backAction = back;
        setContentView(v);
    }

    private int dip(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }

    // TextView.setTextSize() already takes scaled pixels (sp), so this
    // helper must return the sp value unchanged. (v0.7.1 bug: converting
    // sp to px here double-scaled every font on non-mdpi screens.)
    private float sp(int spValue) {
        return spValue;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dip(16), dip(16), dip(16), dip(16));
        l.setBackgroundDrawable(themeBackground());
        return l;
    }

    private LinearLayout columnNoPad() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundDrawable(themeBackground());
        return l;
    }

    private LinearLayout rowOf() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    }

    private LinearLayout.LayoutParams wrapBox(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dip(l), dip(t), dip(r), dip(b));
        return p;
    }

    private LinearLayout.LayoutParams matchBox(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dip(l), dip(t), dip(r), dip(b));
        return p;
    }

    private TextView text(String s, int sizeSp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp(sizeSp));
        t.setTextColor(sizeSp >= 20 ? THEME_TEXT_ACCENT : THEME_TEXT);
        t.setLineSpacing(0, 1.3f);
        return t;
    }

    private TextView textMuted(String s, int sizeSp) {
        TextView t = text(s, sizeSp);
        t.setTextColor(THEME_TEXT_MUTED);
        return t;
    }

    private Button primaryButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(sp(16));
        b.setTextColor(THEME_TEXT);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackgroundDrawable(buttonBackground(THEME_BUTTON, THEME_BUTTON_PRESSED));
        b.setPadding(dip(24), dip(14), dip(24), dip(14));
        b.setMinHeight(dip(48));
        b.setSingleLine(true);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private Button secondaryButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(sp(15));
        b.setTextColor(THEME_TEXT_ACCENT);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(THEME_CARD_BG);
        g.setCornerRadius(dip(8));
        g.setStroke(dip(1), THEME_CARD_BORDER);
        b.setBackgroundDrawable(g);
        b.setPadding(dip(20), dip(12), dip(20), dip(12));
        b.setMinHeight(dip(48));
        b.setSingleLine(true);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private Button iconButton(String s, int minWidthDip) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(sp(18));
        b.setTextColor(THEME_TEXT);
        b.setBackgroundDrawable(buttonBackground(THEME_BUTTON, THEME_BUTTON_PRESSED));
        b.setPadding(dip(12), dip(10), dip(12), dip(10));
        b.setMinHeight(dip(48));
        b.setMinWidth(dip(minWidthDip));
        b.setSingleLine(true);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private Button smallButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(sp(13));
        b.setTextColor(THEME_TEXT);
        b.setBackgroundDrawable(buttonBackground(THEME_BUTTON, THEME_BUTTON_PRESSED));
        b.setPadding(dip(12), dip(8), dip(12), dip(8));
        b.setMinHeight(dip(36));
        b.setSingleLine(true);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setTextColor(THEME_FIELD_TEXT);
        e.setHintTextColor(0xFF8B7FD6);
        e.setTextSize(sp(16));
        e.setBackgroundDrawable(fieldBackground());
        e.setPadding(dip(14), dip(14), dip(14), dip(14));
        e.setMinHeight(dip(48));
        e.setGravity(Gravity.CENTER_VERTICAL);
        return e;
    }

    private GradientDrawable fieldBackground() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(THEME_FIELD_BG);
        g.setCornerRadius(dip(8));
        g.setStroke(dip(1), THEME_CARD_BORDER);
        return g;
    }

    private EditText multiline(String hint, int max) {
        EditText e = field(hint, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setMinLines(3);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setFilters(new InputFilter[] { new InputFilter.LengthFilter(max) });
        e.setMinHeight(dip(100));
        return e;
    }

    private static String str(JSONObject o, String key) {
        if (o == null || o.isNull(key)) {
            return "";
        }
        return o.optString(key, "");
    }

    private static boolean isVerified(String name) {
        return VERIFIED_NAME.equals(name);
    }

    // "@name [blue check]  ·  time" with the name bold.
    private SpannableString nameText(String name, String extra) {
        String s = "@" + name;
        if (isVerified(name)) {
            s += " ✓";
        }
        if (extra != null && extra.length() > 0) {
            s += "  ·  " + extra;
        }
        SpannableString sp = new SpannableString(s);
        sp.setSpan(new StyleSpan(Typeface.BOLD), 0, 1 + name.length(),
                SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (isVerified(name)) {
            int at = 1 + name.length() + 1;
            sp.setSpan(new ForegroundColorSpan(THEME_BADGE), at, at + 1,
                    SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
            sp.setSpan(new StyleSpan(Typeface.BOLD), at, at + 1,
                    SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
            sp.setSpan(new RelativeSizeSpan(1.3f), at, at + 1,
                    SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sp;
    }

    private String friendly(String m) {
        if (m == null) {
            return "Something went wrong. Try again.";
        }
        if (m.indexOf("SESSION_EXPIRED") >= 0 || m.indexOf("HTTP 401") >= 0) {
            return "Your session expired. Please log in again.";
        }
        if (m.indexOf("Invalid login") >= 0 || m.indexOf("invalid_credentials") >= 0) {
            return "Wrong username/email or password. Try again.";
        }
        if (m.indexOf("already registered") >= 0 || m.indexOf("already exists") >= 0) {
            return "That username or email is already taken. Try Log in.";
        }
        if (m.indexOf("Weak password") >= 0 || m.indexOf("at least 6") >= 0) {
            return "Password is too short. Use at least 6 characters.";
        }
        if (m.indexOf("Unable to resolve") >= 0 || m.indexOf("Failed to connect") >= 0
                || m.indexOf("UnknownHost") >= 0 || m.indexOf("timed out") >= 0) {
            return "No internet connection. Check Wi-Fi or mobile data, then try again.";
        }
        if (m.indexOf("Bucket not found") >= 0 || m.indexOf("storage") >= 0) {
            return "Photo upload is not turned on yet on the server.";
        }
        if (m.indexOf("guest") >= 0) {
            return "Guest posting is not turned on yet on the server.";
        }
        if (m.indexOf("HTTP 404") >= 0) {
            return "That post or person could not be found on the server.";
        }
        if (m.indexOf("HTTP 500") >= 0 || m.indexOf("HTTP 502") >= 0
                || m.indexOf("HTTP 503") >= 0) {
            return "Server problem. Wait a minute and try again.";
        }
        if (m.indexOf("HTTP ") >= 0) {
            return "The server said no. Try again in a minute.";
        }
        return m;
    }

    private void async(final Work w, final Runnable ok, final Runnable fail,
            final TextView err) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    w.run();
                    if (ok != null) {
                        runOnUiThread(ok);
                    }
                } catch (final Exception ex) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if ("SESSION_EXPIRED".equals(ex.getMessage())) {
                                showLogin();
                                return;
                            }
                            if (err != null) {
                                err.setText("Error: " + friendly(ex.getMessage()));
                            }
                            if (fail != null) {
                                fail.run();
                            }
                        }
                    });
                }
            }
        }).start();
    }

    private static String timeAgo(String ts) {
        if (ts == null || ts.length() < 19) {
            return "";
        }
        try {
            String head = ts.substring(0, 19);
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d;
            try {
                d = in.parse(head);
            } catch (Exception e) {
                in = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
                in.setTimeZone(TimeZone.getTimeZone("UTC"));
                d = in.parse(head);
            }
            // Adjust for a trailing offset like +02:00 / -05:00 / Z, if present.
            long millis = d.getTime() - offsetMinutes(ts) * 60000L;
            long diff = System.currentTimeMillis() - millis;
            if (diff < -120000L) {
                // Post time is in the future (phone clock behind) - be honest.
                return new SimpleDateFormat("d MMM yyyy", Locale.US).format(new Date(millis));
            }
            if (diff < 45000L) {
                return "just now";
            }
            long sec = diff / 1000L;
            if (sec < 90L) {
                return "1 minute ago";
            }
            long min = sec / 60L;
            if (min < 60L) {
                return min + " minutes ago";
            }
            long hours = min / 60L;
            if (hours < 2L) {
                return "1 hour ago";
            }
            if (hours < 24L) {
                return hours + " hours ago";
            }
            long days = hours / 24L;
            if (days < 2L) {
                return "1 day ago";
            }
            if (days < 7L) {
                return days + " days ago";
            }
            return new SimpleDateFormat("d MMM yyyy", Locale.US).format(new Date(millis));
        } catch (Exception e) {
            return "";
        }
    }

    private static int offsetMinutes(String ts) {
        try {
            if (ts.endsWith("Z")) {
                return 0;
            }
            int idx = -1;
            for (int i = ts.length() - 1; i > 19; i--) {
                char c = ts.charAt(i);
                if (c == '+' || c == '-') {
                    idx = i;
                    break;
                }
            }
            if (idx < 0) {
                return 0;
            }
            int sign = ts.charAt(idx) == '-' ? -1 : 1;
            String off = ts.substring(idx + 1).replace(":", "").replace("Z", "");
            if (off.length() >= 3) {
                int hh = Integer.parseInt(off.substring(0, 2));
                int mm = Integer.parseInt(off.substring(2, 4));
                return sign * (hh * 60 + mm);
            }
            if (off.length() == 2) {
                return sign * Integer.parseInt(off) * 60;
            }
        } catch (Exception ignore) {
        }
        return 0;
    }

    private boolean prefShowViews() {
        return Api.prefs == null || Api.prefs.getBoolean("show_views", true);
    }

    private boolean prefCompact() {
        return Api.prefs != null && Api.prefs.getBoolean("compact_posts", false);
    }

    // ---------- photos ----------

    private void launchPhoto(int requestCode, PhotoCb cb) {
        pendingPhotoCb = cb;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        try {
            startActivityForResult(Intent.createChooser(i, "Choose a photo"), requestCode);
        } catch (Exception e) {
            pendingPhotoCb = null;
            Toast.makeText(this, "No photo picker found on this phone.",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        final PhotoCb cb = pendingPhotoCb;
        pendingPhotoCb = null;
        if (cb == null || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        new Thread(new Runnable() {
            public void run() {
                final byte[] jpg = decodeScaledJpeg(uri, 800);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (jpg != null) {
                            cb.onPhoto(jpg);
                        } else {
                            Toast.makeText(MainActivity.this,
                                    "Could not read that photo. Try a smaller JPG/PNG.",
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private byte[] decodeScaledJpeg(Uri uri, int maxDim) {
        InputStream in = null;
        try {
            in = getContentResolver().openInputStream(uri);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, bounds);
            in.close();
            in = getContentResolver().openInputStream(uri);
            BitmapFactory.Options o = new BitmapFactory.Options();
            int w = bounds.outWidth;
            int h = bounds.outHeight;
            int sample = 1;
            while (w / (sample * 2) >= maxDim && h / (sample * 2) >= maxDim) {
                sample *= 2;
            }
            o.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeStream(in, null, o);
            if (bmp == null) {
                return null;
            }
            int bw = bmp.getWidth();
            int bh = bmp.getHeight();
            if (bw > maxDim || bh > maxDim) {
                float s = Math.min((float) maxDim / bw, (float) maxDim / bh);
                Bitmap scaled = Bitmap.createScaledBitmap(bmp,
                        Math.max(1, (int) (bw * s)), Math.max(1, (int) (bh * s)), true);
                if (scaled != bmp) {
                    bmp.recycle();
                }
                bmp = scaled;
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, bos);
            bmp.recycle();
            return bos.toByteArray();
        } catch (Exception e) {
            return null;
        } finally {
            try {
                if (in != null) {
                    in.close();
                }
            } catch (Exception ignore) {
            }
        }
    }

    private Bitmap decodeScaledBytes(byte[] data, int maxDim) {
        try {
            Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
            if (bmp == null) {
                return null;
            }
            int bw = bmp.getWidth();
            int bh = bmp.getHeight();
            if (bw > maxDim || bh > maxDim) {
                float s = Math.min((float) maxDim / bw, (float) maxDim / bh);
                Bitmap scaled = Bitmap.createScaledBitmap(bmp,
                        Math.max(1, (int) (bw * s)), Math.max(1, (int) (bh * s)), true);
                if (scaled != bmp) {
                    bmp.recycle();
                }
                return scaled;
            }
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private String urlToPath(String url) {
        String host = "https://" + Http.HOST;
        if (url.startsWith(host)) {
            return url.substring(host.length());
        }
        if (url.startsWith("/")) {
            return url;
        }
        return null;
    }

    private void loadImageInto(final String url, final ImageView iv, final int maxPx) {
        if (url == null || url.length() == 0 || iv == null) {
            return;
        }
        Bitmap cached = imgCache.get(url);
        if (cached != null) {
            iv.setImageBitmap(cached);
            iv.setVisibility(View.VISIBLE);
            return;
        }
        final String path = urlToPath(url);
        if (path == null) {
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                try {
                    Http.Resp r = Http.requestBytes("GET", path, null, null, null, null);
                    if (r.status == 200 && r.bodyBytes != null) {
                        final Bitmap b = decodeScaledBytes(r.bodyBytes, maxPx);
                        if (b != null) {
                            imgCache.put(url, b);
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    iv.setImageBitmap(b);
                                    iv.setVisibility(View.VISIBLE);
                                }
                            });
                        }
                    }
                } catch (Exception ignore) {
                }
            }
        }).start();
    }

    // Avatar: draws initial letter on colored circle. If image loads, replaces it.
    private FrameLayout makeAvatar(String name, String url, int sizeDip) {
        int px = dip(sizeDip);
        FrameLayout f = new FrameLayout(this);
        f.setLayoutParams(new LinearLayout.LayoutParams(px, px));
        int color = AVATAR_COLORS[Math.abs(name == null ? 0 : name.hashCode())
                % AVATAR_COLORS.length];

        // Initial letter view
        TextView initial = new TextView(this);
        initial.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        String letter = (name == null || name.length() == 0) ? "?"
                : name.substring(0, 1).toUpperCase(Locale.US);
        initial.setText(letter);
        initial.setTextSize(sp((int) (sizeDip * 0.45f)));
        initial.setTypeface(Typeface.DEFAULT_BOLD);
        initial.setGravity(Gravity.CENTER);
        initial.setTextColor(THEME_TEXT);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        initial.setBackgroundDrawable(g);
        f.addView(initial);

        // Image view (hidden until loaded)
        ImageView iv = new ImageView(this);
        iv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setVisibility(View.GONE);
        // Make image circular
        try {
            GradientDrawable mask = new GradientDrawable();
            mask.setShape(GradientDrawable.OVAL);
            iv.setBackgroundDrawable(mask);
        } catch (Exception ignore) {}
        f.addView(iv);

        if (url != null && url.length() > 0) {
            loadImageInto(url, iv, sizeDip * 2);
        }
        return f;
    }

    // ---------- likes ----------

    private String likeLabel(JSONObject p) {
        boolean liked = p.optBoolean("liked_by_me", false);
        return (liked ? "Liked (" : "Like (") + p.optInt("like_count", 0) + ")";
    }

    private void relabelLike(Button b, JSONObject p) {
        boolean liked = p.optBoolean("liked_by_me", false);
        b.setText(likeLabel(p));
        b.setTextColor(liked ? THEME_LIKE_ACTIVE : THEME_TEXT_ACCENT);
        if (liked) {
            b.setTypeface(Typeface.DEFAULT_BOLD);
        } else {
            b.setTypeface(Typeface.DEFAULT);
        }
    }

    private void toggleLike(final Button b, final JSONObject p, final TextView err,
            final Runnable afterOk) {
        final long pid = p.optLong("id", 0);
        if (pid == 0) {
            return;
        }
        final boolean liked = p.optBoolean("liked_by_me", false);
        b.setEnabled(false);
        async(new Work() {
            public void run() throws Exception {
                if (liked) {
                    Api.unlike(pid);
                } else {
                    Api.like(pid);
                }
            }
        }, new Runnable() {
            public void run() {
                try {
                    p.put("liked_by_me", !liked);
                    p.put("like_count", p.optInt("like_count", 0) + (liked ? -1 : 1));
                } catch (Exception ignore) {
                }
                relabelLike(b, p);
                b.setEnabled(true);
                if (afterOk != null) {
                    afterOk.run();
                }
            }
        }, new Runnable() {
            public void run() {
                b.setEnabled(true);
            }
        }, err);
    }

    private String statsLine(JSONObject p) {
        String s = "Likes " + p.optInt("like_count", 0)
                + "   Replies " + p.optInt("reply_count", 0);
        if (prefShowViews() && p.has("views")) {
            s += "   Views " + p.optLong("views", 0);
        }
        return s;
    }

    // ---------- post rows (Twitter-style feed) ----------

    private View makePostRow(final JSONObject p, final Runnable back) {
        final String author = str(p, "username");
        final long pid = p.optLong("id", 0);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dip(10), dip(10), dip(10), dip(10));
        card.setBackgroundDrawable(cardBackground());
        card.setLayoutParams(matchBox(0, 0, 0, 6));

        // Top row: avatar + name/time
        LinearLayout top = rowOf();
        FrameLayout av = makeAvatar(author, str(p, "avatar_url"), 44);
        av.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (author.length() > 0) {
                    showProfile(author, back);
                }
            }
        });
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setLayoutParams(weighted());
        TextView nameT = new TextView(this);
        nameT.setText(nameText(author, timeAgo(str(p, "created_at"))));
        nameT.setTextSize(sp(15));
        nameT.setSingleLine(true);
        nameT.setEllipsize(TextUtils.TruncateAt.END);
        nameT.setTextColor(THEME_TEXT);
        nameT.setLineSpacing(0, 1.2f);
        nameT.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (author.length() > 0) {
                    showProfile(author, back);
                }
            }
        });

        String bodyText = str(p, "body");
        if (prefCompact() && bodyText.length() > 180) {
            bodyText = bodyText.substring(0, 180) + "...";
        }
        TextView bodyT = text(bodyText, 15);
        bodyT.setTextColor(THEME_TEXT);
        right.addView(nameT);
        right.addView(bodyT, wrapBox(0, 4, 0, 0));
        top.addView(av);
        top.addView(right);
        card.addView(top);

        // Post image
        String img = str(p, "image_url");
        if (img.length() > 0) {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setMaxHeight(dip(400));
            GradientDrawable imgBg = new GradientDrawable();
            imgBg.setColor(0xFF1E1B4B);
            imgBg.setCornerRadius(dip(8));
            iv.setBackgroundDrawable(imgBg);
            iv.setPadding(dip(2), dip(2), dip(2), dip(2));
            loadImageInto(img, iv, 640);
            card.addView(iv, wrapBox(0, 10, 0, 0));
        }

        // Action bar: Like | Reply | Views
        LinearLayout actions = rowOf();
        actions.setPadding(dip(4), dip(8), dip(4), 0);

        final Button likeB = smallButton(likeLabel(p));
        relabelLike(likeB, p);
        likeB.setMinWidth(dip(80));
        likeB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toggleLike(likeB, p, feedStatus, null);
            }
        });

        Button replyB = smallButton("Reply (" + p.optInt("reply_count", 0) + ")");
        replyB.setMinWidth(dip(80));
        replyB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showPost(p, back);
            }
        });

        actions.addView(likeB);
        actions.addView(replyB, wrapBox(12, 0, 0, 0));

        if (prefShowViews() && p.has("views")) {
            TextView vt = textMuted("Views " + p.optLong("views", 0), 12);
            actions.addView(vt, weighted());
        }

        card.addView(actions);

        // Tap card to open post (excluding buttons)
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showPost(p, back);
            }
        });
        return card;
    }

    private void addRows(LinearLayout container, JSONArray arr, Runnable back) {
        container.removeAllViews();
        if (arr == null) {
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            try {
                container.addView(makePostRow(arr.getJSONObject(i), back));
            } catch (Exception ignore) {
            }
        }
    }

    private View makeGuestRow(JSONObject g) {
        String nick = str(g, "nickname");
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dip(10), dip(10), dip(10), dip(10));
        card.setBackgroundDrawable(cardBackground());
        card.setLayoutParams(matchBox(0, 0, 0, 6));

        LinearLayout top = rowOf();
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setLayoutParams(weighted());
        TextView nameT = new TextView(this);
        nameT.setText(nameText(nick, timeAgo(str(g, "created_at"))));
        nameT.setTextSize(sp(15));
        nameT.setSingleLine(true);
        nameT.setEllipsize(TextUtils.TruncateAt.END);
        nameT.setTextColor(THEME_TEXT);
        TextView bodyT = text(str(g, "body"), 15);
        TextView tag = textMuted("Guest post (no account)", 11);
        right.addView(nameT);
        right.addView(bodyT, wrapBox(0, 4, 0, 0));
        right.addView(tag, wrapBox(0, 6, 0, 0));
        top.addView(makeAvatar(nick, "", 44));
        top.addView(right);
        card.addView(top);
        return card;
    }

    private View makePersonRow(final JSONObject pr, final Runnable back) {
        final String name = str(pr, "username");
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dip(14), dip(12), dip(14), dip(12));
        row.setBackgroundDrawable(cardBackground());
        row.setLayoutParams(matchBox(0, 0, 0, 8));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setLayoutParams(weighted());
        TextView nameT = new TextView(this);
        nameT.setText(nameText(name, ""));
        nameT.setTextSize(sp(16));
        nameT.setSingleLine(true);
        nameT.setEllipsize(TextUtils.TruncateAt.END);
        nameT.setTextColor(THEME_TEXT);
        String sub = str(pr, "display_name");
        if (name.equals(Api.username)) {
            sub += (sub.length() > 0 ? "  " : "") + "(You)";
        }
        String bio = str(pr, "bio");
        if (bio.length() > 0) {
            sub += (sub.length() > 0 ? "\n" : "") + bio;
        }
        TextView subT = textMuted(sub, 13);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        right.addView(nameT, textLp);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dip(2);
        right.addView(subT, subLp);
        row.addView(makeAvatar(name, str(pr, "avatar_url"), 44));
        // Weighted (remaining width), NOT wrap-content: with single-line
        // ellipsizing a wrap-content column measures zero-width and the
        // name/subtext disappear (bug seen in Following list v0.7.3).
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rightLp.leftMargin = dip(12);
        row.addView(right, rightLp);
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (name.length() > 0) {
                    showProfile(name, back);
                }
            }
        });
        return row;
    }

    private void addPersonRows(LinearLayout container, JSONArray arr, Runnable back) {
        container.removeAllViews();
        if (arr == null) {
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            try {
                container.addView(makePersonRow(arr.getJSONObject(i), back));
            } catch (Exception ignore) {
            }
        }
    }

    private static String joinIds(List<String> ids) {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append(ids.get(i));
        }
        return sb.toString();
    }

    private ScrollView scrollWith(LinearLayout container) {
        ScrollView sv = new ScrollView(this);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sv.addView(container);
        sv.setLayoutParams(fill());
        sv.setFillViewport(true);
        return sv;
    }

    private LinearLayout listColumn() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dip(4), dip(4), dip(4), dip(4));
        return l;
    }

    private Button backButton(final Runnable back) {
        Button b = secondaryButton("Back");
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (back != null) {
                    back.run();
                }
            }
        });
        return b;
    }

    // ---------- Login / sign up ----------

    private void showLogin() {
        LinearLayout l = column();
        l.setGravity(Gravity.CENTER_VERTICAL);

        TextView logo = text("Chirp", 32);
        logo.setTypeface(Typeface.DEFAULT_BOLD);
        logo.setGravity(Gravity.CENTER);
        l.addView(logo, matchBox(0, 0, 0, 8));
        l.addView(textMuted("Twitter for ancient Android", 13), matchBox(0, 0, 0, 24));

        final EditText user = field("Username or email", InputType.TYPE_CLASS_TEXT);
        final EditText pass = field("Password (min 6 characters)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText email = field("Email (only for sign up)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        final TextView msg = textMuted("", 13);
        msg.setGravity(Gravity.CENTER);
        msg.setMinHeight(dip(20));

        CheckBox showPass = new CheckBox(this);
        showPass.setText("Show password");
        showPass.setTextColor(THEME_TEXT_ACCENT);
        showPass.setTextSize(sp(14));
        showPass.setPadding(0, dip(8), 0, dip(8));
        showPass.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                pass.setInputType(checked ? InputType.TYPE_CLASS_TEXT
                        : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                pass.setSelection(pass.getText().length());
            }
        });

        Button login = primaryButton("Log in");
        Button signup = primaryButton("Sign up");
        Button forgot = secondaryButton("Forgot password?");
        Button guest = secondaryButton("Post as guest (no account)");

        l.addView(user, matchBox(0, 0, 0, 10));
        l.addView(pass, matchBox(0, 0, 0, 10));
        l.addView(showPass, matchBox(0, 0, 0, 10));
        l.addView(email, matchBox(0, 0, 0, 16));
        l.addView(login, matchBox(0, 0, 0, 10));
        l.addView(signup, matchBox(0, 0, 0, 10));
        l.addView(forgot, matchBox(0, 0, 0, 10));
        l.addView(guest, matchBox(0, 0, 0, 24));
        l.addView(textMuted("New here? Type a username, email and password, then Sign up.\nAlready have an account? Log in.", 12), matchBox(0, 0, 0, 10));
        l.addView(msg, matchBox(0, 0, 0, 0));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundDrawable(themeBackground());
        sv.addView(l);
        go(sv, null);

        login.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String id = user.getText().toString().trim();
                final String pw = pass.getText().toString();
                if (id.length() == 0 || pw.length() == 0) {
                    msg.setText("Type your username/email and password.");
                    return;
                }
                msg.setText("Logging in...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.signIn(id, pw);
                    }
                }, new Runnable() {
                    public void run() {
                        showFeed();
                    }
                }, null, msg);
            }
        });

        signup.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String name = user.getText().toString().trim();
                final String pw = pass.getText().toString();
                final String mail = email.getText().toString().trim();
                if (name.length() < 3 || !name.matches("[A-Za-z0-9_]+")) {
                    msg.setText("Username must be at least 3 letters/numbers/_ (no spaces).");
                    return;
                }
                if (mail.indexOf("@") < 0) {
                    msg.setText("Type a valid email for sign up.");
                    return;
                }
                if (pw.length() < 6) {
                    msg.setText("Password must be at least 6 characters.");
                    return;
                }
                msg.setText("Creating your account...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.signUp(name, pw, mail);
                    }
                }, new Runnable() {
                    public void run() {
                        showFeed();
                    }
                }, null, msg);
            }
        });

        forgot.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String mail = email.getText().toString().trim();
                if (mail.indexOf("@") < 0) {
                    mail = user.getText().toString().trim();
                }
                if (mail.indexOf("@") < 0) {
                    msg.setText("Type your email above, then tap Forgot password.");
                    return;
                }
                final String m = mail;
                msg.setText("Sending reset email...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.forgotPassword(m);
                    }
                }, new Runnable() {
                    public void run() {
                        msg.setText("If that email has an account, a reset email is on its way.\nCheck your inbox (needs Supabase email enabled).");
                    }
                }, null, msg);
            }
        });

        guest.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final Runnable toLogin = new Runnable() {
                    public void run() {
                        showLogin();
                    }
                };
                showGuestCompose(toLogin);
            }
        });
    }

    // ---------- Guest posting ----------

    private void showGuestCompose(final Runnable back) {
        LinearLayout l = column();
        TextView title = text("Post as guest", 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        l.addView(title, matchBox(0, 0, 0, 8));
        l.addView(textMuted("No account needed. Pick a nickname and post, IRC-style.\nGuests cannot like, follow or edit a profile.", 13), matchBox(0, 0, 0, 20));

        final EditText nick = field("Guest nickname (3-20 letters/numbers/_)", InputType.TYPE_CLASS_TEXT);
        if (Api.username != null) {
            nick.setText(Api.username);
        }
        final EditText body = multiline("What's happening? (up to 1000 characters)", 1000);
        final TextView st = textMuted("", 13);
        st.setGravity(Gravity.CENTER);
        st.setMinHeight(dip(20));
        Button post = primaryButton("Post as guest");
        l.addView(nick, matchBox(0, 0, 0, 10));
        l.addView(body, matchBox(0, 0, 0, 10));
        l.addView(post, matchBox(0, 0, 0, 10));
        if (back != null) {
            l.addView(backButton(back), matchBox(0, 0, 0, 10));
        }
        l.addView(st, matchBox(0, 0, 0, 0));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundDrawable(themeBackground());
        sv.addView(l);
        go(sv, back);

        post.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String n = nick.getText().toString().trim();
                final String t = body.getText().toString().trim();
                if (!n.matches("[A-Za-z0-9_]{3,20}")) {
                    st.setText("Nickname must be 3-20 letters/numbers/_.");
                    return;
                }
                if (t.length() == 0) {
                    st.setText("Write something first.");
                    return;
                }
                st.setText("Posting as guest...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.guestPost(n, t);
                    }
                }, new Runnable() {
                    public void run() {
                        body.setText("");
                        st.setText("Guest post sent! Logged-in users see it in the Guests tab.");
                    }
                }, null, st);
            }
        });
    }

    // ---------- Feed ----------

    private void setTabStyles(Button[] tabs, int active) {
        for (int i = 0; i < tabs.length; i++) {
            if (i == active) {
                tabs[i].setTextColor(THEME_TEXT_ACCENT);
                tabs[i].setTypeface(Typeface.DEFAULT_BOLD);
                GradientDrawable g = new GradientDrawable();
                g.setColor(0x33FFFFFF);
                g.setCornerRadius(dip(8));
                tabs[i].setBackgroundDrawable(g);
            } else {
                tabs[i].setTextColor(THEME_TEXT_MUTED);
                tabs[i].setTypeface(Typeface.DEFAULT);
                tabs[i].setBackgroundDrawable(null);
            }
        }
    }

    private void clearPendingPhoto() {
        pendingPostPhoto = null;
        if (feedPhotoPreview != null) {
            feedPhotoPreview.setImageBitmap(null);
            feedPhotoPreview.setVisibility(View.GONE);
        }
        if (feedPhotoBtn != null) {
            feedPhotoBtn.setText("Photo");
        }
    }

    private void showFeed() {
        LinearLayout root = columnNoPad();

        // Header bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dip(12), dip(7), dip(12), dip(7));
        header.setBackgroundColor(0xCC000000); // semi-transparent dark

        TextView title = text("Chirp", 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(THEME_TEXT);
        title.setLayoutParams(weighted());

        Button refresh = iconButton("↻", 44);
        refresh.setMinHeight(dip(40));
        refresh.setContentDescription("Refresh");
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                refreshFeed();
            }
        });

        Button menu = smallButton("Menu");
        menu.setMinHeight(dip(40));
        menu.setContentDescription("Menu");
        menu.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openDrawer();
            }
        });

        header.addView(title);
        header.addView(refresh, wrapBox(8, 0, 0, 0));
        header.addView(menu, wrapBox(8, 0, 0, 0));
        root.addView(header);

        // Signed in as
        LinearLayout userBar = new LinearLayout(this);
        userBar.setOrientation(LinearLayout.HORIZONTAL);
        userBar.setGravity(Gravity.CENTER_VERTICAL);
        userBar.setPadding(dip(16), dip(6), dip(16), dip(6));
        userBar.setBackgroundColor(0x88000000);
        TextView signed = textMuted("Signed in as @" + Api.username + (isVerified(Api.username) ? " ✓" : ""), 13);
        signed.setGravity(Gravity.CENTER);
        signed.setLayoutParams(weighted());
        userBar.addView(signed);
        root.addView(userBar);

        // Tabs
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setGravity(Gravity.CENTER);
        tabs.setPadding(dip(12), dip(5), dip(12), dip(5));
        final Button allB = new Button(this);
        allB.setText("All");
        allB.setTextSize(sp(12));
        allB.setSingleLine(true);
        allB.setBackgroundDrawable(null);
        allB.setPadding(dip(12), dip(6), dip(12), dip(6));
        final Button follB = new Button(this);
        follB.setText("Following");
        follB.setTextSize(sp(12));
        follB.setSingleLine(true);
        follB.setBackgroundDrawable(null);
        follB.setPadding(dip(12), dip(6), dip(12), dip(6));
        final Button guestB = new Button(this);
        guestB.setText("Guests");
        guestB.setTextSize(sp(12));
        guestB.setSingleLine(true);
        guestB.setBackgroundDrawable(null);
        guestB.setPadding(dip(12), dip(6), dip(12), dip(6));
        final Button[] tabArr = new Button[] { allB, follB, guestB };
        allB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                feedTab = 0;
                setTabStyles(tabArr, feedTab);
                refreshFeed();
            }
        });
        follB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                feedTab = 1;
                setTabStyles(tabArr, feedTab);
                refreshFeed();
            }
        });
        guestB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                feedTab = 2;
                setTabStyles(tabArr, feedTab);
                refreshFeed();
            }
        });
        tabs.addView(allB);
        tabs.addView(follB, wrapBox(8, 0, 0, 0));
        tabs.addView(guestB, wrapBox(8, 0, 0, 0));
        setTabStyles(tabArr, feedTab);
        root.addView(tabs);

        // Big Post button opens the dedicated compose screen.
        LinearLayout feedTop = new LinearLayout(this);
        feedTop.setOrientation(LinearLayout.VERTICAL);
        feedTop.setPadding(dip(12), dip(8), dip(12), dip(4));
        feedTop.setBackgroundColor(0x88000000);
        Button composeOpen = primaryButton("Post something");
        composeOpen.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showCompose();
            }
        });
        feedTop.addView(composeOpen);
        feedStatus = textMuted("", 12);
        feedStatus.setGravity(Gravity.CENTER);
        feedStatus.setMinHeight(dip(18));
        feedTop.addView(feedStatus, wrapBox(0, 4, 0, 0));
        root.addView(feedTop);

        // Posts list
        feedPostsCol = listColumn();
        root.addView(scrollWith(feedPostsCol));

        // Slide-in drawer from the right edge (or the Menu button).
        FrameLayout frame = new FrameLayout(this);
        frame.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        final View scrim = new View(this);
        scrim.setBackgroundColor(0x66000000);
        scrim.setVisibility(View.GONE);
        scrim.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                closeDrawer();
            }
        });
        frame.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout drawer = makeDrawer();
        drawer.setVisibility(View.GONE);
        frame.addView(drawer, new FrameLayout.LayoutParams(
                dip(230), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT));
        feedFrame = frame;
        drawerPanel = drawer;
        drawerScrim = scrim;
        go(frame, null);

        refreshFeed();
    }

    private LinearLayout makeDrawer() {
        LinearLayout d = new LinearLayout(this);
        d.setOrientation(LinearLayout.VERTICAL);
        d.setPadding(dip(12), dip(12), dip(12), dip(12));
        d.setBackgroundColor(0xFF2E1065);
        TextView t = text("Menu", 20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        d.addView(t, matchBox(0, 4, 0, 12));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        String[] labels = {
            "New post", "Refresh feed", "My profile", "Search people",
            "People to follow", "Who I follow", "My followers",
            "Account settings", "Guest posting", "Log out"
        };
        for (int i = 0; i < labels.length; i++) {
            final int which = i;
            Button b = which == 9 ? secondaryButton(labels[i]) : primaryButton(labels[i]);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    closeDrawer();
                    switch (which) {
                        case 0:
                            showCompose();
                            break;
                        case 1:
                            feedTab = 0;
                            showFeed();
                            break;
                        case 2:
                            showProfile(Api.username, toFeed);
                            break;
                        case 3:
                            showSearch(toFeed);
                            break;
                        case 4:
                            showDiscovery(toFeed);
                            break;
                        case 5:
                            showFollowList(Api.username, true, toFeed);
                            break;
                        case 6:
                            showFollowList(Api.username, false, toFeed);
                            break;
                        case 7:
                            showAccount(toFeed);
                            break;
                        case 8:
                            showGuestCompose(toFeed);
                            break;
                        case 9:
                            Api.logout();
                            showLogin();
                            break;
                        default:
                            break;
                    }
                }
            });
            col.addView(b, matchBox(0, 0, 0, 8));
        }
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(fill());
        sv.addView(col);
        d.addView(sv);
        Button close = secondaryButton("Close");
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                closeDrawer();
            }
        });
        d.addView(close, matchBox(0, 8, 0, 0));
        return d;
    }

    private void showCompose() {
        LinearLayout l = column();
        TextView title = text("New post", 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        l.addView(title, matchBox(0, 0, 0, 16));

        final EditText box = multiline("What's happening?", 1000);
        box.setMinLines(5);
        box.setMinHeight(dip(140));
        final TextView counter = textMuted("0 / 1000", 13);
        counter.setGravity(Gravity.RIGHT);
        box.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }
            public void afterTextChanged(Editable s) {
                counter.setText(s.length() + " / 1000");
            }
        });

        feedPhotoPreview = new ImageView(this);
        feedPhotoPreview.setAdjustViewBounds(true);
        feedPhotoPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        feedPhotoPreview.setMaxHeight(dip(200));
        feedPhotoPreview.setVisibility(View.GONE);
        GradientDrawable pvBg = new GradientDrawable();
        pvBg.setColor(0xFF1E1B4B);
        pvBg.setCornerRadius(dip(8));
        feedPhotoPreview.setBackgroundDrawable(pvBg);
        feedPhotoPreview.setPadding(dip(4), dip(4), dip(4), dip(4));
        feedPhotoBtn = secondaryButton("Photo");
        feedPhotoBtn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dip(40)));

        final Button postBtn = primaryButton("Post");
        Button cancel = secondaryButton("Cancel");
        final TextView st = textMuted("", 13);
        st.setGravity(Gravity.CENTER);
        st.setMinHeight(dip(20));

        LinearLayout previewRow = rowOf();
        previewRow.addView(feedPhotoPreview, new LinearLayout.LayoutParams(dip(80), dip(80)));
        previewRow.addView(feedPhotoBtn, wrapBox(10, 0, 0, 0));
        l.addView(box, matchBox(0, 0, 0, 6));
        l.addView(counter, matchBox(0, 0, 0, 10));
        l.addView(previewRow, matchBox(0, 0, 0, 10));
        l.addView(postBtn, matchBox(0, 0, 0, 10));
        l.addView(cancel, matchBox(0, 0, 0, 10));
        l.addView(st);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundDrawable(themeBackground());
        sv.addView(l);
        go(sv, toFeed);
        clearPendingPhoto();

        feedPhotoBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (pendingPostPhoto != null) {
                    clearPendingPhoto();
                    return;
                }
                launchPhoto(REQ_POST_PHOTO, new PhotoCb() {
                    public void onPhoto(byte[] jpg) {
                        pendingPostPhoto = jpg;
                        Bitmap b = BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
                        if (b != null && feedPhotoPreview != null) {
                            feedPhotoPreview.setImageBitmap(b);
                            feedPhotoPreview.setVisibility(View.VISIBLE);
                        }
                        if (feedPhotoBtn != null) {
                            feedPhotoBtn.setText("Remove photo");
                        }
                    }
                });
            }
        });
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toFeed.run();
            }
        });
        postBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = box.getText().toString().trim();
                if (t.length() == 0 && pendingPostPhoto == null) {
                    st.setText("Write something first (or attach a photo).");
                    return;
                }
                final byte[] photo = pendingPostPhoto;
                postBtn.setEnabled(false);
                st.setText("Posting...");
                async(new Work() {
                    public void run() throws Exception {
                        String url = null;
                        if (photo != null) {
                            url = Api.uploadImage(photo, "post-images");
                        }
                        Api.post(t, 0, url);
                    }
                }, new Runnable() {
                    public void run() {
                        box.setText("");
                        clearPendingPhoto();
                        postBtn.setEnabled(true);
                        feedTab = 0;
                        showFeed();
                    }
                }, new Runnable() {
                    public void run() {
                        postBtn.setEnabled(true);
                    }
                }, st);
            }
        });
    }

    private void refreshFeed() {
        if (feedStatus == null || feedPostsCol == null) {
            return;
        }
        feedStatus.setText("Loading...");
        if (feedTab == 2) {
            async(new Work() {
                public void run() throws Exception {
                    guestBox[0] = Api.guestFeed();
                }
            }, new Runnable() {
                public void run() {
                    LinearLayout c = feedPostsCol;
                    if (c == null) {
                        return;
                    }
                    c.removeAllViews();
                    JSONArray a = guestBox[0];
                    if (a != null) {
                        for (int i = 0; i < a.length(); i++) {
                            try {
                                c.addView(makeGuestRow(a.getJSONObject(i)));
                            } catch (Exception ignore) {
                            }
                        }
                    }
                    feedStatus.setText(a == null || a.length() == 0
                            ? "No guest posts yet. Be the first: Menu > Guest posting."
                            : a.length() + " guest posts");
                }
            }, null, feedStatus);
            return;
        }
        if (feedTab == 1) {
            follEmpty[0] = null;
            follBox[0] = null;
            async(new Work() {
                public void run() throws Exception {
                    List<String> ids = Api.followingIds();
                    if (ids.isEmpty()) {
                        follEmpty[0] = "You are not following anyone yet.\nUse Menu > People to follow someone.";
                    } else {
                        String filter = "parent_id=is.null&order=created_at.desc"
                                + "&author_id=in.(" + joinIds(ids) + ")";
                        follBox[0] = Api.feed(filter);
                    }
                }
            }, new Runnable() {
                public void run() {
                    if (follEmpty[0] != null) {
                        if (feedPostsCol != null) {
                            feedPostsCol.removeAllViews();
                        }
                        if (feedStatus != null) {
                            feedStatus.setText(follEmpty[0]);
                        }
                    } else if (feedPostsCol != null) {
                        addRows(feedPostsCol, follBox[0], toFeed);
                        if (feedStatus != null) {
                            feedStatus.setText((follBox[0] == null ? 0 : follBox[0].length())
                                    + " posts from people you follow");
                        }
                    }
                }
            }, null, feedStatus);
            return;
        }
        async(new Work() {
            public void run() throws Exception {
                allBox[0] = Api.feed("parent_id=is.null&order=created_at.desc");
            }
        }, new Runnable() {
            public void run() {
                if (feedPostsCol != null) {
                    addRows(feedPostsCol, allBox[0], toFeed);
                    if (feedStatus != null) {
                        feedStatus.setText(allBox[0] == null || allBox[0].length() == 0
                                ? "No posts yet. Say hello below!"
                                : allBox[0].length() + " posts");
                    }
                }
            }
        }, null, feedStatus);
    }

    private final JSONArray[] allBox = new JSONArray[] { null };
    private final JSONArray[] follBox = new JSONArray[] { null };
    private final String[] follEmpty = new String[] { null };
    private final JSONArray[] guestBox = new JSONArray[] { null };

    // ---------- Main menu (replaces the 4 big buttons) ----------

    private void showMainMenu() {
        String[] items = {
            "New post (scroll to top)",
            "Refresh feed",
            "My profile",
            "Search people",
            "People to follow",
            "Who I follow",
            "My followers",
            "Account settings",
            "Guest posting (no account)",
            "Log out"
        };
        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle("Chirp menu");
        b.setItems(items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                switch (which) {
                    case 0:
                    case 1:
                        feedTab = 0;
                        showFeed();
                        break;
                    case 2:
                        showProfile(Api.username, toFeed);
                        break;
                    case 3:
                        showSearch(toFeed);
                        break;
                    case 4:
                        showDiscovery(toFeed);
                        break;
                    case 5:
                        showFollowList(Api.username, true, toFeed);
                        break;
                    case 6:
                        showFollowList(Api.username, false, toFeed);
                        break;
                    case 7:
                        showAccount(toFeed);
                        break;
                    case 8:
                        showGuestCompose(toFeed);
                        break;
                    case 9:
                        Api.logout();
                        showLogin();
                        break;
                    default:
                        break;
                }
            }
        });
        b.create().show();
    }

    // ---------- Search / discovery / follow lists ----------

    private void showSearch(final Runnable back) {
        LinearLayout root = column();
        TextView title = text("Search people", 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title, matchBox(0, 0, 0, 16));

        final EditText q = field("Username or name (at least 2 letters)", InputType.TYPE_CLASS_TEXT);
        Button btn = primaryButton("Search");
        final TextView st = textMuted("", 13);
        st.setGravity(Gravity.CENTER);
        st.setMinHeight(dip(20));
        final LinearLayout col = listColumn();
        root.addView(q, matchBox(0, 0, 0, 10));
        root.addView(btn, matchBox(0, 0, 0, 10));
        root.addView(st, matchBox(0, 0, 0, 10));
        root.addView(col, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView screenScroll = new ScrollView(this);
        screenScroll.setBackgroundDrawable(themeBackground());
        screenScroll.setFillViewport(true);
        screenScroll.addView(root);
        go(screenScroll, back);

        final Runnable[] self = new Runnable[1];
        self[0] = new Runnable() {
            public void run() {
                showSearch(back);
            }
        };
        btn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String query = q.getText().toString().trim();
                if (query.length() < 2) {
                    st.setText("Type at least 2 letters to search.");
                    return;
                }
                st.setText("Searching...");
                final JSONArray[] box = new JSONArray[] { null };
                async(new Work() {
                    public void run() throws Exception {
                        box[0] = Api.searchProfiles(query);
                    }
                }, new Runnable() {
                    public void run() {
                        addPersonRows(col, box[0], self[0]);
                        st.setText(box[0] == null || box[0].length() == 0
                                ? "No people found for \"" + query + "\"."
                                : box[0].length() + " people found");
                    }
                }, null, st);
            }
        });
    }

    private void showDiscovery(final Runnable back) {
        LinearLayout root = column();
        TextView title = text("People to follow", 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title, matchBox(0, 0, 0, 8));
        root.addView(textMuted("Tap a person to see their profile and Follow them.", 13), matchBox(0, 0, 0, 16));
        final TextView st = textMuted("Loading...", 13);
        st.setGravity(Gravity.CENTER);
        st.setMinHeight(dip(20));
        final LinearLayout col = listColumn();
        root.addView(st, matchBox(0, 0, 0, 10));
        root.addView(col, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView screenScroll = new ScrollView(this);
        screenScroll.setBackgroundDrawable(themeBackground());
        screenScroll.setFillViewport(true);
        screenScroll.addView(root);
        go(screenScroll, back);

        final Runnable[] self = new Runnable[1];
        self[0] = new Runnable() {
            public void run() {
                showDiscovery(back);
            }
        };
        final JSONArray[] box = new JSONArray[] { null };
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.recentProfiles();
            }
        }, new Runnable() {
            public void run() {
                addPersonRows(col, box[0], self[0]);
                st.setText(box[0] == null || box[0].length() == 0
                        ? "No people yet."
                        : box[0].length() + " people - tap one to follow them");
            }
        }, null, st);
    }

    private void showFollowList(final String name, final boolean followingMine,
            final Runnable back) {
        LinearLayout root = column();
        TextView title = text((followingMine ? "Following" : "Followers") + " of @" + name, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title, matchBox(0, 0, 0, 16));
        final TextView st = textMuted("Loading...", 13);
        st.setGravity(Gravity.CENTER);
        st.setMinHeight(dip(20));
        final LinearLayout col = listColumn();
        root.addView(st, matchBox(0, 0, 0, 10));
        root.addView(col, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView screenScroll = new ScrollView(this);
        screenScroll.setBackgroundDrawable(themeBackground());
        screenScroll.setFillViewport(true);
        screenScroll.addView(root);
        go(screenScroll, back);

        final Runnable[] self = new Runnable[1];
        self[0] = new Runnable() {
            public void run() {
                showFollowList(name, followingMine, back);
            }
        };
        final JSONArray[] box = new JSONArray[] { null };
        async(new Work() {
            public void run() throws Exception {
                JSONObject pr = Api.profile(name);
                if (pr == null) {
                    throw new Exception("No such user @" + name);
                }
                box[0] = Api.followsProfiles(pr.optString("id"), followingMine);
            }
        }, new Runnable() {
            public void run() {
                addPersonRows(col, box[0], self[0]);
                st.setText(box[0] == null || box[0].length() == 0
                        ? (followingMine ? "Not following anyone yet."
                                : "No followers yet.")
                        : box[0].length() + (followingMine ? " following" : " followers"));
            }
        }, null, st);
    }

    // ---------- Post detail / replies ----------

    private void loadReplies(final JSONObject p, final LinearLayout col,
            final TextView st, final Runnable backToHere) {
        final JSONArray[] box = new JSONArray[] { null };
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.feed("parent_id=eq." + p.optLong("id", 0)
                        + "&order=created_at.asc");
            }
        }, new Runnable() {
            public void run() {
                addRows(col, box[0], backToHere);
                if (st != null) {
                    st.setText(box[0] == null || box[0].length() == 0
                            ? "No replies yet. Be the first!"
                            : box[0].length() + " replies");
                }
            }
        }, null, st);
    }

    private void showPost(final JSONObject p, final Runnable back) {
        final String author = str(p, "username");
        final long pid = p.optLong("id", 0);

        final Runnable[] self = new Runnable[1];
        self[0] = new Runnable() {
            public void run() {
                showPost(p, back);
            }
        };

        LinearLayout root = columnNoPad();

        // Post header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dip(14), dip(12), dip(14), dip(12));
        header.setBackgroundColor(0xCC000000);
        FrameLayout av = makeAvatar(author, str(p, "avatar_url"), 44);
        av.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (author.length() > 0) {
                    showProfile(author, self[0]);
                }
            }
        });
        TextView nameT = new TextView(this);
        nameT.setText(nameText(author, timeAgo(str(p, "created_at"))));
        nameT.setTextSize(sp(15));
        nameT.setSingleLine(true);
        nameT.setEllipsize(TextUtils.TruncateAt.END);
        nameT.setTextColor(THEME_TEXT);
        nameT.setLayoutParams(weighted());
        nameT.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (author.length() > 0) {
                    showProfile(author, self[0]);
                }
            }
        });
        Button backBtn = smallButton("Back");
        backBtn.setMinHeight(dip(40));
        backBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (back != null) {
                    back.run();
                }
            }
        });
        header.addView(av);
        header.addView(nameT);
        header.addView(backBtn);
        root.addView(header);

        // Post content card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dip(14), dip(14), dip(14), dip(14));
        card.setBackgroundDrawable(cardBackground());
        card.setLayoutParams(matchBox(16, 12, 16, 0));

        TextView bodyT = text(str(p, "body"), 17);
        bodyT.setTextColor(THEME_TEXT);
        card.addView(bodyT);

        String img = str(p, "image_url");
        if (img.length() > 0) {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setMaxHeight(dip(400));
            GradientDrawable imgBg = new GradientDrawable();
            imgBg.setColor(0xFF1E1B4B);
            imgBg.setCornerRadius(dip(8));
            iv.setBackgroundDrawable(imgBg);
            iv.setPadding(dip(2), dip(2), dip(2), dip(2));
            loadImageInto(img, iv, 800);
            card.addView(iv, wrapBox(0, 12, 0, 0));
        }

        final TextView stats = textMuted(statsLine(p), 13);
        stats.setGravity(Gravity.START);
        card.addView(stats, wrapBox(0, 12, 0, 0));

        // Actions
        LinearLayout actions = rowOf();
        actions.setPadding(dip(4), dip(8), dip(4), 0);

        final Button likeB = smallButton(likeLabel(p));
        relabelLike(likeB, p);
        likeB.setMinWidth(dip(80));
        likeB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toggleLike(likeB, p, stats, new Runnable() {
                    public void run() {
                        stats.setText(statsLine(p));
                    }
                });
            }
        });
        Button profileB = smallButton("Profile");
        profileB.setMinWidth(dip(80));
        profileB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (author.length() > 0) {
                    showProfile(author, self[0]);
                }
            }
        });
        actions.addView(likeB);
        actions.addView(profileB, wrapBox(12, 0, 0, 0));
        card.addView(actions);

        if (author.equals(Api.username)) {
            Button del = smallButton("Delete post");
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    async(new Work() {
                        public void run() throws Exception {
                            Api.deletePost(pid);
                        }
                    }, new Runnable() {
                        public void run() {
                            if (back != null) {
                                back.run();
                            } else {
                                showFeed();
                            }
                        }
                    }, null, stats);
                }
            });
            card.addView(del, wrapBox(0, 8, 0, 0));
        }
        root.addView(card);

        // Replies section
        LinearLayout repliesHeader = new LinearLayout(this);
        repliesHeader.setOrientation(LinearLayout.HORIZONTAL);
        repliesHeader.setGravity(Gravity.CENTER_VERTICAL);
        repliesHeader.setPadding(dip(16), dip(16), dip(16), dip(8));
        TextView replTitle = text("Replies", 18);
        replTitle.setTypeface(Typeface.DEFAULT_BOLD);
        replTitle.setTextColor(THEME_TEXT);
        repliesHeader.addView(replTitle, weighted());
        root.addView(repliesHeader);

        final TextView st = textMuted("", 13);
        st.setGravity(Gravity.CENTER);
        st.setMinHeight(dip(20));
        root.addView(st);

        final LinearLayout repliesCol = listColumn();
        root.addView(repliesCol, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Reply compose
        LinearLayout replyCompose = new LinearLayout(this);
        replyCompose.setOrientation(LinearLayout.HORIZONTAL);
        replyCompose.setPadding(dip(16), dip(12), dip(16), dip(16));
        replyCompose.setBackgroundColor(0x88000000);
        final EditText replyBox = multiline("Write a reply...", 1000);
        replyBox.setMinHeight(dip(60));
        replyBox.setLayoutParams(weighted());
        Button send = primaryButton("Reply");
        send.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dip(44)));
        replyCompose.addView(replyBox);
        replyCompose.addView(send, wrapBox(12, 0, 0, 0));
        root.addView(replyCompose);

        ScrollView postScroll = new ScrollView(this);
        postScroll.setBackgroundDrawable(themeBackground());
        postScroll.setFillViewport(true);
        postScroll.addView(root);
        go(postScroll, back);

        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = replyBox.getText().toString().trim();
                if (t.length() == 0) {
                    st.setText("Write a reply first.");
                    return;
                }
                st.setText("Posting reply...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.post(t, pid);
                    }
                }, new Runnable() {
                    public void run() {
                        replyBox.setText("");
                        loadReplies(p, repliesCol, st, self[0]);
                    }
                }, null, st);
            }
        });

        loadReplies(p, repliesCol, st, self[0]);

        new Thread(new Runnable() {
            public void run() {
                Api.recordView(pid);
            }
        }).start();
    }

    // ---------- Profile ----------

    private void showProfile(final String name, final Runnable back) {
        final Runnable[] self = new Runnable[1];
        self[0] = new Runnable() {
            public void run() {
                showProfile(name, back);
            }
        };

        final JSONObject[] prof = new JSONObject[] { null };
        final boolean[] following = new boolean[] { false };
        final int[] followers = new int[] { 0 };

        LinearLayout root = columnNoPad();

        // Profile header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dip(16), dip(24), dip(16), dip(16));
        header.setBackgroundColor(0xCC000000);
        header.setGravity(Gravity.CENTER_HORIZONTAL);

        final FrameLayout av = makeAvatar(name, "", 80);
        final ImageView avImg = (ImageView) av.getChildAt(1);
        TextView nameT = new TextView(this);
        nameT.setText(nameText(name, ""));
        nameT.setTextSize(sp(22));
        nameT.setSingleLine(true);
        nameT.setEllipsize(TextUtils.TruncateAt.END);
        nameT.setTypeface(Typeface.DEFAULT_BOLD);
        nameT.setTextColor(THEME_TEXT);
        nameT.setGravity(Gravity.CENTER);
        header.addView(av);
        header.addView(nameT, wrapBox(0, 10, 0, 0));

        root.addView(header);

        // Info card
        LinearLayout infoCard = new LinearLayout(this);
        infoCard.setOrientation(LinearLayout.VERTICAL);
        infoCard.setPadding(dip(16), dip(16), dip(16), dip(16));
        infoCard.setBackgroundDrawable(cardBackground());
        infoCard.setLayoutParams(matchBox(16, 12, 16, 0));

        final TextView info = textMuted("", 14);
        info.setLineSpacing(0, 1.4f);
        infoCard.addView(info);

        root.addView(infoCard);

        // Stats row
        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.setGravity(Gravity.CENTER);
        statsRow.setPadding(dip(16), dip(16), dip(16), dip(8));
        final Button followersB = new Button(this);
        followersB.setTextSize(sp(13));
        followersB.setTextColor(THEME_TEXT_ACCENT);
        followersB.setBackgroundDrawable(null);
        followersB.setPadding(dip(16), dip(8), dip(16), dip(8));
        final Button followingB = new Button(this);
        followingB.setTextSize(sp(13));
        followingB.setTextColor(THEME_TEXT_ACCENT);
        followingB.setBackgroundDrawable(null);
        followingB.setPadding(dip(16), dip(8), dip(16), dip(8));
        final TextView postsT = textMuted("", 13);
        postsT.setGravity(Gravity.CENTER);
        postsT.setLayoutParams(weighted());
        followersB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showFollowList(name, false, self[0]);
            }
        });
        followingB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showFollowList(name, true, self[0]);
            }
        });
        statsRow.addView(followersB);
        statsRow.addView(followingB, wrapBox(24, 0, 0, 0));
        statsRow.addView(postsT, wrapBox(24, 0, 0, 0));
        root.addView(statsRow);

        // Action buttons
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER);
        actionRow.setPadding(dip(16), dip(8), dip(16), dip(16));
        final boolean isMe = name.equals(Api.username);
        final Button followB = primaryButton("Follow");
        followB.setVisibility(isMe ? View.GONE : View.VISIBLE);
        final Button editB = primaryButton("Edit profile");
        editB.setVisibility(isMe ? View.VISIBLE : View.GONE);
        final Button photoB = secondaryButton("Change photo");
        photoB.setVisibility(isMe ? View.VISIBLE : View.GONE);
        actionRow.addView(followB);
        actionRow.addView(editB, wrapBox(12, 0, 0, 0));
        actionRow.addView(photoB, wrapBox(12, 0, 0, 0));
        root.addView(actionRow);

        final TextView st = textMuted("", 13);
        st.setGravity(Gravity.CENTER);
        st.setMinHeight(dip(20));
        root.addView(st, matchBox(16, 0, 16, 8));

        final LinearLayout postsCol = listColumn();
        root.addView(postsCol, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(backButton(back), matchBox(16, 8, 16, 16));
        ScrollView profileScroll = new ScrollView(this);
        profileScroll.setBackgroundDrawable(themeBackground());
        profileScroll.setFillViewport(true);
        profileScroll.addView(root);
        go(profileScroll, back);

        final Runnable render = new Runnable() {
            public void run() {
                if (prof[0] == null) {
                    return;
                }
                JSONObject o = prof[0];
                String s = "";
                String dn = str(o, "display_name");
                if (dn.length() > 0) {
                    s += dn + "\n";
                }
                String bio = str(o, "bio");
                if (bio.length() > 0) {
                    s += bio + "\n";
                }
                String loc = str(o, "location");
                if (loc.length() > 0) {
                    s += "Location: " + loc + "\n";
                }
                String web = str(o, "website");
                if (web.length() > 0) {
                    s += "Web: " + web + "\n";
                }
                if (isVerified(name)) {
                    s += "\n✓ Verified account — this is the owner of Chirp.";
                }
                info.setText(s);
                String avUrl = str(o, "avatar_url");
                if (avUrl.length() > 0) {
                    loadImageInto(avUrl, avImg, 192);
                }
                followersB.setText("Followers " + o.optInt("followers", 0));
                followingB.setText("Following " + o.optInt("following", 0));
                postsT.setText("Posts " + o.optInt("posts", 0));
                followB.setText(following[0] ? "Following (tap to unfollow)" : "Follow");
            }
        };

        followB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] == null) {
                    return;
                }
                final String pid = prof[0].optString("id");
                final boolean was = following[0];
                followB.setEnabled(false);
                async(new Work() {
                    public void run() throws Exception {
                        if (was) {
                            Api.unfollow(pid);
                        } else {
                            Api.follow(pid);
                        }
                    }
                }, new Runnable() {
                    public void run() {
                        following[0] = !was;
                        followers[0] += was ? -1 : 1;
                        followB.setEnabled(true);
                        render.run();
                    }
                }, new Runnable() {
                    public void run() {
                        followB.setEnabled(true);
                    }
                }, st);
            }
        });

        editB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showEditProfile(prof[0], self[0]);
            }
        });

        photoB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                launchPhoto(REQ_AVATAR_PHOTO, new PhotoCb() {
                    public void onPhoto(final byte[] jpg) {
                        st.setText("Uploading profile photo...");
                        async(new Work() {
                            public void run() throws Exception {
                                String url = Api.uploadImage(jpg, "avatars");
                                JSONObject f = new JSONObject();
                                f.put("avatar_url", url);
                                Api.updateProfileFields(name, f);
                                imgCache.remove(url);
                            }
                        }, new Runnable() {
                            public void run() {
                                st.setText("Profile photo updated.");
                                showProfile(name, back);
                            }
                        }, null, st);
                    }
                });
            }
        });

        st.setText("Loading...");
        final JSONArray[] feedBox = new JSONArray[] { null };
        async(new Work() {
            public void run() throws Exception {
                prof[0] = Api.profile(name);
                if (prof[0] == null) {
                    throw new Exception("No such user @" + name);
                }
                following[0] = prof[0].optBoolean("i_follow", false);
                followers[0] = prof[0].optInt("followers", 0);
                feedBox[0] = Api.feed("author_id=eq." + prof[0].optString("id")
                        + "&parent_id=is.null&order=created_at.desc");
            }
        }, new Runnable() {
            public void run() {
                render.run();
                addRows(postsCol, feedBox[0], self[0]);
                st.setText("");
            }
        }, null, st);
    }

    private void showEditProfile(final JSONObject prof, final Runnable done) {
        LinearLayout l = column();
        TextView title = text("Edit profile", 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        l.addView(title, matchBox(0, 0, 0, 8));
        l.addView(textMuted("Profile photo: use \"Change photo\" on your profile.\nExtra fields (location/website) appear after the server setup.", 12), matchBox(0, 0, 0, 20));

        final EditText dn = field("Display name (up to 40 characters)", InputType.TYPE_CLASS_TEXT);
        dn.setText(prof == null ? "" : str(prof, "display_name"));
        dn.setFilters(new InputFilter[] { new InputFilter.LengthFilter(40) });
        final EditText bio = multiline("Bio (up to 200 characters)", 200);
        bio.setText(prof == null ? "" : str(prof, "bio"));
        final EditText loc = field("Location (optional)", InputType.TYPE_CLASS_TEXT);
        final EditText web = field("Website (optional)", InputType.TYPE_CLASS_TEXT);
        final boolean hasLoc = prof != null && prof.has("location");
        final boolean hasWeb = prof != null && prof.has("website");
        if (hasLoc) {
            loc.setText(str(prof, "location"));
        }
        if (hasWeb) {
            web.setText(str(prof, "website"));
        }
        final TextView st = textMuted("", 13);
        st.setGravity(Gravity.CENTER);
        st.setMinHeight(dip(20));
        final Button save = primaryButton("Save");
        Button cancel = secondaryButton("Cancel");
        l.addView(dn, matchBox(0, 0, 0, 10));
        l.addView(bio, matchBox(0, 0, 0, 10));
        if (hasLoc) {
            l.addView(loc, matchBox(0, 0, 0, 10));
        }
        if (hasWeb) {
            l.addView(web, matchBox(0, 0, 0, 10));
        }
        LinearLayout row = rowOf();
        row.addView(save, weighted());
        LinearLayout.LayoutParams cancelLp = weighted();
        cancelLp.leftMargin = dip(12);
        row.addView(cancel, cancelLp);
        l.addView(row, matchBox(0, 16, 0, 0));
        l.addView(st, matchBox(0, 10, 0, 0));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundDrawable(themeBackground());
        sv.addView(l);
        go(sv, done);

        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final JSONObject f = new JSONObject();
                try {
                    f.put("display_name", dn.getText().toString().trim());
                    f.put("bio", bio.getText().toString().trim());
                    if (hasLoc) {
                        f.put("location", loc.getText().toString().trim());
                    }
                    if (hasWeb) {
                        f.put("website", web.getText().toString().trim());
                    }
                } catch (Exception e) {
                    st.setText("Error: " + e.getMessage());
                    return;
                }
                save.setEnabled(false);
                st.setText("Saving...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.updateProfileFields(Api.username, f);
                    }
                }, new Runnable() {
                    public void run() {
                        done.run();
                    }
                }, new Runnable() {
                    public void run() {
                        save.setEnabled(true);
                    }
                }, st);
            }
        });

        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                done.run();
            }
        });
    }

    // ---------- Account settings ----------

    private void showAccount(final Runnable back) {
        LinearLayout l = column();
        TextView title = text("Account settings", 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        l.addView(title, matchBox(0, 0, 0, 8));

        TextView who = new TextView(this);
        who.setText(nameText(Api.username, ""));
        who.setTextSize(sp(18));
        who.setTypeface(Typeface.DEFAULT_BOLD);
        who.setTextColor(THEME_TEXT);
        who.setGravity(Gravity.CENTER);
        l.addView(who, matchBox(0, 0, 0, 4));
        if (isVerified(Api.username)) {
            l.addView(textMuted("Verified owner account.", 13), matchBox(0, 0, 0, 16));
        }

        // Change password
        TextView pwTitle = text("Change password", 16);
        pwTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pwTitle.setTextColor(THEME_TEXT_ACCENT);
        l.addView(pwTitle, matchBox(0, 20, 0, 10));
        final EditText newPass = field("New password (min 6 characters)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        CheckBox showPass = new CheckBox(this);
        showPass.setText("Show password");
        showPass.setTextColor(THEME_TEXT_ACCENT);
        showPass.setTextSize(sp(14));
        showPass.setPadding(0, dip(8), 0, dip(8));
        showPass.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                newPass.setInputType(checked ? InputType.TYPE_CLASS_TEXT
                        : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                newPass.setSelection(newPass.getText().length());
            }
        });
        final Button changePw = primaryButton("Change password");
        final TextView st = textMuted("", 13);
        st.setGravity(Gravity.CENTER);
        st.setMinHeight(dip(20));
        l.addView(newPass, matchBox(0, 0, 0, 10));
        l.addView(showPass, matchBox(0, 0, 0, 10));
        l.addView(changePw, matchBox(0, 0, 0, 10));

        // Preferences
        TextView prefTitle = text("Preferences on this phone", 16);
        prefTitle.setTypeface(Typeface.DEFAULT_BOLD);
        prefTitle.setTextColor(THEME_TEXT_ACCENT);
        l.addView(prefTitle, matchBox(0, 24, 0, 10));
        final CheckBox showViews = new CheckBox(this);
        showViews.setText("Show view counts in feed");
        showViews.setTextColor(THEME_TEXT_ACCENT);
        showViews.setTextSize(sp(14));
        showViews.setPadding(0, dip(10), 0, dip(10));
        showViews.setChecked(prefShowViews());
        showViews.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                if (Api.prefs != null) {
                    Api.prefs.edit().putBoolean("show_views", checked).commit();
                }
            }
        });
        final CheckBox compact = new CheckBox(this);
        compact.setText("Compact posts (shorten long posts in feed)");
        compact.setTextColor(THEME_TEXT_ACCENT);
        compact.setTextSize(sp(14));
        compact.setPadding(0, dip(10), 0, dip(10));
        compact.setChecked(prefCompact());
        compact.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                if (Api.prefs != null) {
                    Api.prefs.edit().putBoolean("compact_posts", checked).commit();
                }
            }
        });
        l.addView(showViews);
        l.addView(compact);

        Button guestB = secondaryButton("Guest posting");
        guestB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Runnable toAccount = new Runnable() {
                    public void run() {
                        showAccount(back);
                    }
                };
                showGuestCompose(toAccount);
            }
        });
        Button logout = secondaryButton("Log out");
        logout.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Api.logout();
                showLogin();
            }
        });
        l.addView(guestB, matchBox(0, 24, 0, 10));
        l.addView(logout, matchBox(0, 10, 0, 10));
        l.addView(backButton(back), matchBox(0, 10, 0, 0));
        l.addView(st, matchBox(0, 10, 0, 0));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundDrawable(themeBackground());
        sv.addView(l);
        go(sv, back);

        changePw.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String pw = newPass.getText().toString();
                if (pw.length() < 6) {
                    st.setText("Password must be at least 6 characters.");
                    return;
                }
                changePw.setEnabled(false);
                st.setText("Changing password...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.changePassword(pw);
                    }
                }, new Runnable() {
                    public void run() {
                        newPass.setText("");
                        changePw.setEnabled(true);
                        st.setText("Password changed. Use it next time you log in.");
                    }
                }, new Runnable() {
                    public void run() {
                        changePw.setEnabled(true);
                    }
                }, st);
            }
        });
    }
}
