package app.chirp.old;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.ExifInterface;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.media.MediaScannerConnection;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.MediaStore;
import android.text.ClipboardManager;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.LinkMovementMethod;
import android.text.method.PasswordTransformationMethod;
import android.text.method.TransformationMethod;
import android.text.style.ClickableSpan;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {

    // ---------- themes (set by applyTheme) ----------
    static int BG, CARD, CARD2, ACCENT, ACCENT_DARK, TEXT, SUB, LAV, LIKE, ON_ACCENT;
    static final String[] THEMES = { "Purple", "Slate", "Plum", "Forest", "Light", "Black",
            "Sunset", "Ocean", "Rose" };
    static final String[] SIZES = { "Tiny", "Small", "Medium", "Large", "Huge" };
    static final int[] SIZE_PT = { 11, 13, 15, 17, 20 };
    static final String[] QUALITY = { "Low (small and fast)", "Medium", "High",
            "Original (up to 5 MB)" };
    static final String[] QUALITY_SHORT = { "Low", "Medium", "High", "Original" };

    static final String[] ACCENT_KEYS = { "purple", "blue", "pink", "teal", "orange", "red" };
    static final int[] ACCENT_COLORS = { 0xFF9B5DE5, 0xFF4EA8FF, 0xFFFF5FA2, 0xFF2EC4B6,
            0xFFFFA14A, 0xFFFF5252 };
    static final String[] TIMELINES = { "Everyone", "Following", "Photos & videos", "Most liked" };

    static final String RULES = "1. Be kind. No bullying, hate or threats.\n"
            + "2. No illegal content, and nothing sexual involving children. Ever.\n"
            + "3. No spam, scams or fake accounts.\n"
            + "4. Do not share other people's private information.\n"
            + "5. Only post photos and videos you are allowed to share.\n"
            + "6. The owner can remove posts and ban accounts that break these rules.";

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int REQ_PHOTO = 1;
    static final int REQ_CAMERA = 2;
    static final int REQ_VIDEO = 3;
    static final int REQ_AVATAR = 4;
    static final int REQ_COVER = 5;
    static final int REQ_CHAT_PHOTO = 6;
    static final int PAGE = 20;
    static final long MAX_BYTES = 5L * 1024L * 1024L;

    static void applyTheme(int t) {
        TEXT = 0xFFFFFFFF;
        ON_ACCENT = 0xFFFFFFFF;
        LIKE = 0xFFFF5C8A;
        if (t == 1) {
            BG = 0xFF0F151C; CARD = 0xFF19222D; CARD2 = 0xFF253241;
            ACCENT = 0xFF58B8FF; ACCENT_DARK = 0xFF2E85C4; SUB = 0xFF9FB0C3; LAV = 0xFFD8E7F7;
        } else if (t == 2) {
            BG = 0xFF17101F; CARD = 0xFF231830; CARD2 = 0xFF33234A;
            ACCENT = 0xFFB07CFF; ACCENT_DARK = 0xFF7E4FD0; SUB = 0xFFB8A8D0; LAV = 0xFFE5D9FF;
        } else if (t == 3) {
            BG = 0xFF0C1712; CARD = 0xFF14261D; CARD2 = 0xFF1E3A2C;
            ACCENT = 0xFF3DDC84; ACCENT_DARK = 0xFF2AA866; SUB = 0xFFA5C4B2; LAV = 0xFFD8F5E4;
            ON_ACCENT = 0xFF05301A;
        } else if (t == 4) {
            BG = 0xFFF5F7FA; CARD = 0xFFFFFFFF; CARD2 = 0xFFE8EDF3;
            ACCENT = 0xFF2F6FD0; ACCENT_DARK = 0xFF1F4F9E; SUB = 0xFF5C6773; LAV = 0xFF1D3A66;
            TEXT = 0xFF101418; LIKE = 0xFFE0307E;
        } else if (t == 5) {
            BG = 0xFF000000; CARD = 0xFF111214; CARD2 = 0xFF1E2024;
            ACCENT = 0xFF4C9AFF; ACCENT_DARK = 0xFF2F6FD0; SUB = 0xFF9AA3AF; LAV = 0xFFDCE6F5;
        } else if (t == 6) {
            BG = 0xFF1B0E08; CARD = 0xFF2A160D; CARD2 = 0xFF3E2114;
            ACCENT = 0xFFFF8A3D; ACCENT_DARK = 0xFFCC6620; SUB = 0xFFD9B49F; LAV = 0xFFFFE0CC;
            LIKE = 0xFFFFD166; ON_ACCENT = 0xFF1B0E08;
        } else if (t == 7) {
            BG = 0xFF041A22; CARD = 0xFF0A2833; CARD2 = 0xFF113B4B;
            ACCENT = 0xFF2EC4B6; ACCENT_DARK = 0xFF1F9086; SUB = 0xFF95C2CC; LAV = 0xFFD6F5F0;
            ON_ACCENT = 0xFF04222A;
        } else if (t == 8) {
            BG = 0xFF1E0A12; CARD = 0xFF2E121D; CARD2 = 0xFF44202E;
            ACCENT = 0xFFF0648D; ACCENT_DARK = 0xFFC4476C; SUB = 0xFFD4A6B5; LAV = 0xFFFFD6E2;
        } else {
            BG = 0xFF140B24; CARD = 0xFF241640; CARD2 = 0xFF33225A;
            ACCENT = 0xFF9B5DE5; ACCENT_DARK = 0xFF7440B8; SUB = 0xFFB9A8DA; LAV = 0xFFE3D4FF;
        }
        int oa = Api.prefs == null ? -1 : Api.prefs.getInt("themeaccent", -1);
        if (oa >= 0 && oa < ACCENT_COLORS.length) {
            ACCENT = ACCENT_COLORS[oa];
            ACCENT_DARK = darkenColor(ACCENT, 0.78f);
            ON_ACCENT = luminance(ACCENT) > 0.6f ? 0xFF101018 : 0xFFFFFFFF;
        }
    }

    static int darkenColor(int c, float f) {
        int r = (int) (((c >> 16) & 255) * f);
        int g = (int) (((c >> 8) & 255) * f);
        int b = (int) ((c & 255) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static float luminance(int c) {
        return (0.299f * ((c >> 16) & 255) + 0.587f * ((c >> 8) & 255) + 0.114f * (c & 255))
                / 255f;
    }

    private interface Work {
        void run() throws Exception;
    }

    private interface Opener {
        InputStream open() throws IOException;
    }

    private interface Loader {
        ArrayList<String> load() throws Exception;
    }

    private interface Submit {
        void go(String[] values);
    }

    private static class Row {
        ImageView avatar;
        TextView name;
        TextView verified;
        TextView time;
        TextView body;
        TextView tags;
        TextView like;
        TextView meta;
        LinearLayout actions;
        View content;
        JSONObject item;
        Button actReply;
        Button actRepost;
        Button actLike;
        Button actBookmark;
        Button actMore;
    }

    // ---------- state ----------
    private float density;
    private final Handler handler = new Handler();
    private Runnable backAction;
    private final Runnable toHome = new Runnable() {
        public void run() {
            showHome();
        }
    };

    private int timeline;
    private final ArrayList<JSONObject> posts = new ArrayList<JSONObject>();
    private PostAdapter adapter;
    private boolean homeLoaded;
    private long homeLoadedAt;
    private int homeFirst;
    private boolean hasMore;
    private boolean versionChecked;
    private String updateNote = "";
    private TextView status;
    private ProgressBar spinner;
    private Button moreBtn;
    private TextView undoBar;
    private TextView banner;

    private JSONObject delPost;
    private int delIndex;
    private Runnable delRunnable;

    private byte[] pendingData;
    private byte[] pendingThumb;
    private String pendingType;
    private String pendingExt;
    private String pendingMime;
    private TextView attachLabel;
    private TextView pickErr;
    private Runnable pickDone;
    private File camFile;

    private final HashMap<String, Bitmap> bmpCache = new HashMap<String, Bitmap>();
    private final HashMap<String, ArrayList<JSONObject>> chatCache =
            new HashMap<String, ArrayList<JSONObject>>();
    private final HashMap<String, Bitmap> avatarCache = new HashMap<String, Bitmap>();
    private final ExecutorService avatarPool = Executors.newSingleThreadExecutor();

    // 0.9 state
    private long composeCommunity = 0;
    private int[] unread = { 0, 0 };
    private boolean adminFlag;
    private Button notifChip;
    private Button msgChip;
    private Button reqChip;
    private Button adminChip;
    private boolean coverPick;
    private MediaRecorder recorder;
    private File recFile;
    private Runnable recTick;
    private TextView recStatus;
    private boolean recChat;
    private String recChatPeer;
    private String chatPhotoPeer;
    private MediaPlayer player;
    private File audioFile;

    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (android.os.Build.VERSION.SDK_INT >= 11) {
            getWindow().setFlags(0x01000000, 0x01000000);
        }
        density = getResources().getDisplayMetrics().density;
        Api.init(this);
        Http.init(getAssets());
        applyTheme(Api.prefs.getInt("theme", 0));
        timeline = Api.prefs.getInt("timeline", 0);
        if (Api.accessToken != null && Api.username != null) {
            showHome();
        } else {
            showLogin();
        }
    }

    protected void onPause() {
        flushPendingDelete();
        stopAudio();
        super.onPause();
    }

    public void onBackPressed() {
        if (backAction != null) {
            backAction.run();
        } else {
            super.onBackPressed();
        }
    }

    // ==================== look and feel helpers ====================
    private int dp(int v) {
        return (int) (v * density + 0.5f);
    }

    private GradientDrawable box(int color, int radiusDp) {
        // Each view needs its own drawable; sharing them breaks drawing on Android 2.x.
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private Drawable pressable(int normal, int pressed, int radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] { android.R.attr.state_pressed }, box(pressed, radiusDp));
        s.addState(new int[] {}, box(normal, radiusDp));
        return s;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(TEXT);
        return t;
    }

    private TextView sub(String s, int size) {
        TextView t = text(s, size);
        t.setTextColor(SUB);
        return t;
    }

    private TextView title(String s) {
        TextView t = text(s, 26);
        t.setTextColor(ACCENT);
        t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private Button styled(String s, boolean primary, int size) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(size);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(primary ? ON_ACCENT : LAV);
        b.setBackgroundDrawable(pressable(primary ? ACCENT : CARD2,
                primary ? ACCENT_DARK : CARD, 10));
        b.setPadding(dp(8), dp(8), dp(8), dp(8));
        b.setMinHeight(dp(40));
        return b;
    }

    private Button small(String s, boolean primary) {
        Button b = styled(s, primary, 12);
        b.setMinHeight(dp(34));
        b.setPadding(dp(8), dp(4), dp(8), dp(4));
        return b;
    }

    // A text line that takes no space while it is empty.
    private class StatusText extends TextView {
        StatusText() {
            super(MainActivity.this);
            setTextSize(13);
            setTextColor(SUB);
            setVisibility(View.GONE);
        }

        public void setText(CharSequence t, TextView.BufferType type) {
            super.setText(t, type);
            setVisibility(t == null || t.length() == 0 ? View.GONE : View.VISIBLE);
        }
    }

    private TextView statusText() {
        return new StatusText();
    }

    private Button button(String s) {
        return styled(s, true, 15);
    }

    private Button button2(String s) {
        return styled(s, false, 14);
    }

    private TextView tag(String s, int color) {
        TextView t = text(s, 10);
        t.setTextColor(0xFFFFFFFF);
        t.setBackgroundDrawable(box(color, 4));
        t.setPadding(dp(5), dp(1), dp(5), dp(1));
        return t;
    }

    private void styleEdit(EditText e) {
        e.setTextColor(TEXT);
        e.setHintTextColor(SUB);
        e.setBackgroundDrawable(box(CARD, 10));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(inputType);
        styleEdit(e);
        return e;
    }

    private EditText multiline(String hint, int max) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setMinLines(2);
        e.setGravity(Gravity.TOP);
        e.setFilters(new InputFilter[] { new InputFilter.LengthFilter(max) });
        styleEdit(e);
        return e;
    }

    // Shows "used/max" under a field and keeps it up to date.
    private void addCounter(LinearLayout parent, final EditText e, final int max) {
        final TextView c = sub(e.getText().length() + "/" + max, 10);
        c.setGravity(Gravity.RIGHT);
        parent.addView(c, wide());
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int d) {
            }

            public void afterTextChanged(Editable s) {
                c.setText(s.length() + "/" + max);
            }
        });
    }

    private CheckBox checkbox(String s) {
        CheckBox c = new CheckBox(this);
        c.setText(s);
        c.setTextColor(SUB);
        return c;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(10), dp(10), dp(10), dp(10));
        l.setBackgroundColor(BG);
        return l;
    }

    private LinearLayout rowOf() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private LinearLayout.LayoutParams weighted() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1f);
        p.setMargins(dp(3), dp(3), dp(3), dp(3));
        return p;
    }

    private LinearLayout.LayoutParams wrapLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(WRAP, WRAP);
        p.setMargins(dp(3), dp(3), dp(3), dp(3));
        return p;
    }

    private LinearLayout.LayoutParams wide() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, WRAP);
        p.setMargins(0, dp(4), 0, dp(4));
        return p;
    }

    private LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(MATCH, 0, 1f);
    }

    private void add(LinearLayout parent, View v) {
        parent.addView(v, wide());
    }

    private ListView styledList() {
        ListView lv = new ListView(this);
        lv.setCacheColorHint(0);
        lv.setDivider(new ColorDrawable(0));
        lv.setDividerHeight(dp(8));
        lv.setSelector(new ColorDrawable(0x33FFFFFF));
        return lv;
    }

    private int textSize() {
        int s = Api.prefs.getInt("textsize", 2);
        return SIZE_PT[s < 0 || s >= SIZE_PT.length ? 2 : s];
    }

    private boolean lowData() {
        return Api.prefs.getBoolean("lowdata", false);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private boolean online() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Exception e) {
            return true;
        }
    }

    private ArrayAdapter<String> adapterFor(ArrayList<String> list) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, list) {
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                TextView t = (TextView) v;
                t.setTextColor(TEXT);
                t.setTextSize(textSize());
                t.setBackgroundDrawable(box(CARD, 10));
                t.setPadding(dp(12), dp(10), dp(12), dp(10));
                return v;
            }
        };
    }

    private ImageView imageView() {
        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setBackgroundColor(CARD);
        iv.setVisibility(View.GONE);
        return iv;
    }

    // ==================== screens and navigation ====================
    private void go(View v, Runnable back) {
        backAction = back;
        setContentView(v);
    }

    private void screen(View content, int tab, Runnable back) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        // Only leave space for the system navigation bar if the phone has one.
        int nav = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        int bottom = 0;
        if (android.os.Build.VERSION.SDK_INT >= 14 && nav > 0) {
            bottom = getResources().getDimensionPixelSize(nav);
        }
        // On big screens keep the content in a comfortable centered column.
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int side = screenW > dp(640) ? (screenW - dp(640)) / 2 : 0;
        root.setPadding(side, 0, side, bottom);
        root.addView(content, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        root.addView(tabBar(tab), new LinearLayout.LayoutParams(MATCH, WRAP));
        go(root, back);
    }

    private View tabBar(int active) {
        LinearLayout bar = rowOf();
        bar.setBackgroundColor(CARD);
        bar.setPadding(dp(3), dp(3), dp(3), dp(3));
        String[] names = { "Home", "Search", "Me", "Settings" };
        for (int i = 0; i < names.length; i++) {
            final int t = i;
            Button b = small(names[i], i == active);
            b.setTextSize(12);
            b.setSingleLine(true);
            b.setPadding(dp(4), dp(6), dp(4), dp(6));
            b.setMinHeight(dp(42));
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    openTab(t);
                }
            });
            bar.addView(b, weighted());
        }
        return bar;
    }

    private void openTab(int t) {
        if (t == 0) {
            showHome();
        } else if (t == 1) {
            showSearch();
        } else if (t == 2) {
            showProfile(Api.username, toHome);
        } else {
            showSettings();
        }
    }

    // Runs work in the background, then runs ok (or shows the error and runs fail).
    private void async(final Work w, final Runnable ok, final Runnable fail,
            final TextView err) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    w.run();
                    if (ok != null) {
                        runOnUiThread(ok);
                    }
                } catch (final Throwable ex) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if ("SESSION_EXPIRED".equals(ex.getMessage())) {
                                showLogin();
                                return;
                            }
                            if (err != null) {
                                err.setText(friendly(ex));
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

    private String friendly(Throwable ex) {
        String m = ex.getMessage() == null ? "" : ex.getMessage();
        if (ex instanceof OutOfMemoryError) {
            return "The phone ran out of memory. Try a smaller picture or a lower photo quality.";
        }
        if (!online()) {
            return "No internet connection.";
        }
        if (ex instanceof java.net.UnknownHostException) {
            return "Can't reach the server. Check your internet connection.";
        }
        if (ex instanceof java.net.SocketTimeoutException) {
            return "The server took too long to answer. Try again.";
        }
        if (ex instanceof java.net.SocketException) {
            return "The connection was lost. Check your internet and try again.";
        }
        if (m.indexOf("Blocked an insecure connection") >= 0) {
            return m;
        }
        if (m.indexOf("duplicate key") >= 0) {
            return "That is already taken.";
        }
        if (m.indexOf("row-level security") >= 0) {
            return "You are not allowed to do that.";
        }
        if (m.indexOf("profiles_birthday_check") >= 0) {
            return "Birthday must be 40 characters or fewer.";
        }
        if (m.indexOf("profiles_pronouns_check") >= 0) {
            return "Pronouns must be 60 characters or fewer.";
        }
        if (m.indexOf("profiles_links_check") >= 0) {
            return "Links must be 400 characters or fewer.";
        }
        if (m.indexOf("profiles_display_name_check") >= 0) {
            return "Display name must be 40 characters or fewer.";
        }
        if (m.indexOf("profiles_bio_check") >= 0) {
            return "Bio must be 200 characters or fewer.";
        }
        if (m.indexOf("profiles_location_check") >= 0) {
            return "Location must be 40 characters or fewer.";
        }
        if (m.indexOf("profiles_website_check") >= 0) {
            return "Website must be 100 characters or fewer.";
        }
        if (m.indexOf("communities_name_check") >= 0) {
            return "Community name must be 3 to 40 characters.";
        }
        if (m.indexOf("communities_description_check") >= 0) {
            return "Community description must be 300 characters or fewer.";
        }
        if (m.indexOf("Admins only") >= 0) {
            return "Only admins can do that.";
        }
        if (m.indexOf("You cannot ban yourself") >= 0) {
            return "You cannot ban yourself.";
        }
        if (m.indexOf("check constraint") >= 0) {
            return "That does not fit the rules. Check the length and format of the fields.";
        }
        if (m.indexOf("exceeded the maximum allowed size") >= 0) {
            return "That file is too big (limit 5 MB).";
        }
        if (m.length() == 0) {
            return "Something went wrong. Try again.";
        }
        return m;
    }

    // ==================== small utilities ====================
    private static String str(JSONObject o, String key) {
        if (o == null || o.isNull(key)) {
            return "";
        }
        return o.optString(key, "");
    }

    private static Date parseTime(String ts) {
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            return in.parse(ts.substring(0, 19));
        } catch (Exception e) {
            return null;
        }
    }

    private static String timeAgo(String ts) {
        Date d = parseTime(ts);
        if (d == null) {
            return ts;
        }
        long min = (System.currentTimeMillis() - d.getTime()) / 60000L;
        if (min < 1) {
            return "just now";
        }
        if (min < 60) {
            return min + " min ago";
        }
        long hours = min / 60;
        if (hours < 24) {
            return hours + (hours == 1 ? " hour ago" : " hours ago");
        }
        if (hours < 48) {
            return "yesterday";
        }
        return new SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).format(d);
    }

    private static long ageMinutes(String ts) {
        Date d = parseTime(ts);
        if (d == null) {
            return 9999L;
        }
        return (System.currentTimeMillis() - d.getTime()) / 60000L;
    }

    private int accentColor(String key) {
        for (int i = 0; i < ACCENT_KEYS.length; i++) {
            if (ACCENT_KEYS[i].equals(key)) {
                return ACCENT_COLORS[i];
            }
        }
        return ACCENT;
    }

    private String mediaTag(JSONObject o) {
        String mt = str(o, "media_type");
        if (mt.equals("photo")) {
            return "[photo]";
        }
        if (mt.equals("video")) {
            return "[video]";
        }
        if (mt.equals("audio")) {
            return "[voice note]";
        }
        return "";
    }

    private String describePerson(JSONObject o) {
        String s = "@" + str(o, "username");
        String dn = str(o, "display_name");
        if (dn.length() > 0) {
            s += "  (" + dn + ")";
        }
        s += "\nfollowers: " + o.optInt("followers", 0) + "   posts: " + o.optInt("posts", 0);
        String bio = str(o, "bio");
        if (bio.length() > 0) {
            if (bio.length() > 80) {
                bio = bio.substring(0, 80) + "...";
            }
            s += "\n" + bio;
        }
        return s;
    }

    private void fillPosts(JSONArray a, boolean reset, ArrayList<JSONObject> store) {
        if (reset) {
            store.clear();
        }
        if (a == null) {
            return;
        }
        try {
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (delPost != null && o.optLong("id") == delPost.optLong("id")) {
                    continue;
                }
                store.add(o);
            }
        } catch (Exception ignore) {
        }
    }

    private void fillPeople(JSONArray a, ArrayList<JSONObject> store, ArrayList<String> labels) {
        store.clear();
        labels.clear();
        if (a == null) {
            return;
        }
        try {
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                store.add(o);
                labels.add(describePerson(o));
            }
        } catch (Exception ignore) {
        }
    }

    // Makes @mentions and web links tappable.
    private CharSequence linkify(String body, final Runnable returnTo) {
        SpannableStringBuilder sb = new SpannableStringBuilder(body);
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(@[A-Za-z0-9_]{3,20})|(https?://[^\\s]+)|(#[A-Za-z0-9_]{2,30})")
                .matcher(body);
        while (m.find()) {
            final String hit = m.group();
            ClickableSpan span = new ClickableSpan() {
                public void onClick(View v) {
                    if (hit.startsWith("@")) {
                        showProfile(hit.substring(1).toLowerCase(), returnTo);
                    } else if (hit.startsWith("#")) {
                        showHashtag(hit.substring(1), returnTo);
                    } else {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(hit)));
                        } catch (Exception e) {
                            toast("No web browser could open that link.");
                        }
                    }
                }

                public void updateDrawState(TextPaint ds) {
                    ds.setColor(ACCENT);
                    ds.setUnderlineText(true);
                }
            };
            sb.setSpan(span, m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    // ==================== round profile pictures ====================
    private Bitmap circle(Bitmap src, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint();
        p.setAntiAlias(true);
        c.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        c.drawBitmap(src, null, new Rect(0, 0, size, size), p);
        return out;
    }

    private Bitmap letterAvatar(String name, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint();
        p.setAntiAlias(true);
        p.setColor(ACCENT);
        c.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setColor(0xFFFFFFFF);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size * 0.5f);
        String letter = name.length() > 0 ? name.substring(0, 1).toUpperCase() : "?";
        c.drawText(letter, size / 2f, size / 2f - (p.descent() + p.ascent()) / 2f, p);
        return out;
    }

    private void bindAvatar(final ImageView iv, final String path, final String name,
            final int size) {
        final String key = path.length() > 0 ? path : "letter:" + name;
        iv.setTag(key);
        Bitmap cached = avatarCache.get(key);
        if (cached != null) {
            iv.setImageBitmap(cached);
            return;
        }
        iv.setImageBitmap(letterAvatar(name, size));
        if (path.length() == 0) {
            return;
        }
        avatarPool.execute(new Runnable() {
            public void run() {
                try {
                    File f = new File(getCacheDir(), "av_" + Math.abs(path.hashCode()) + ".jpg");
                    byte[] data;
                    if (f.exists() && f.length() > 0) {
                        data = readBytes(fileOpener(f), MAX_BYTES);
                    } else {
                        data = Api.download(path);
                        FileOutputStream out = new FileOutputStream(f);
                        try {
                            out.write(data);
                        } finally {
                            out.close();
                        }
                    }
                    Bitmap raw = decode(data, size);
                    if (raw == null) {
                        return;
                    }
                    final Bitmap round = circle(raw, size);
                    raw.recycle();
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (avatarCache.size() > 40) {
                                avatarCache.clear();
                            }
                            avatarCache.put(key, round);
                            if (key.equals(iv.getTag())) {
                                iv.setImageBitmap(round);
                            }
                        }
                    });
                } catch (Throwable ignore) {
                }
            }
        });
    }

    // ==================== timeline rows ====================
    private class PostAdapter extends ArrayAdapter<JSONObject> {
        Runnable rowBack = toHome;
        private Row openRow;

        PostAdapter(ArrayList<JSONObject> list) {
            super(MainActivity.this, 0, list);
        }

        private View buildRow(Row h) {
            LinearLayout row = rowOf();
            row.setPadding(dp(10), dp(10), dp(10), dp(10));
            row.setBackgroundDrawable(box(CARD, 10));
            h.avatar = new ImageView(MainActivity.this);
            row.addView(h.avatar, new LinearLayout.LayoutParams(dp(40), dp(40)));
            LinearLayout col = new LinearLayout(MainActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(10), 0, 0, 0);
            LinearLayout head = rowOf();
            h.name = text("", 14);
            h.name.setTypeface(null, Typeface.BOLD);
            h.name.setSingleLine(true);
            h.verified = tag("verified", 0xFF4EA8FF);
            h.time = sub("", 12);
            h.time.setVisibility(View.GONE);
            head.addView(h.name, new LinearLayout.LayoutParams(WRAP, WRAP));
            head.addView(h.verified, wrapLp());
            col.addView(head);
            h.body = text("", textSize());
            col.addView(h.body);
            h.tags = sub("", 12);
            col.addView(h.tags);
            LinearLayout foot = rowOf();
            h.like = text("", 13);
            h.like.setClickable(true);
            h.like.setBackgroundDrawable(pressable(CARD2, ACCENT_DARK, 8));
            h.like.setPadding(dp(10), dp(6), dp(10), dp(6));
            h.meta = sub("", 12);
            h.meta.setPadding(dp(10), 0, 0, 0);
            h.meta.setGravity(Gravity.CENTER_VERTICAL);
            foot.addView(h.like, wrapLp());
            foot.addView(h.meta, wrapLp());
            col.addView(foot);
            row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
            final Row fh = h;
            final GestureDetector gd = new GestureDetector(MainActivity.this,
                    new GestureDetector.SimpleOnGestureListener() {
                        public boolean onDown(MotionEvent e) {
                            return true;
                        }

                        public boolean onSingleTapConfirmed(MotionEvent e) {
                            if (fh.item != null) {
                                showPost(fh.item, rowBack);
                            }
                            return true;
                        }

                        public void onLongPress(MotionEvent e) {
                            if (fh.item != null) {
                                rowMenu(fh.item);
                            }
                        }

                        public boolean onDoubleTap(MotionEvent e) {
                            if (fh.item != null) {
                                toggleLike(fh.item, fh);
                            }
                            return true;
                        }

                        public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                            if (e1 == null || e2 == null) {
                                return false;
                            }
                            float dx = e2.getX() - e1.getX();
                            float dy = Math.abs(e2.getY() - e1.getY());
                            if (dx > dp(50) && dy < Math.abs(dx)) {
                                if (fh.item != null) {
                                    postActions(fh.item, fh);
                                }
                                return true;
                            }
                            return false;
                        }
                    });
            row.setOnTouchListener(new View.OnTouchListener() {
                public boolean onTouch(View v, MotionEvent e) {
                    return gd.onTouchEvent(e);
                }
            });
            return row;
        }

        private void postActions(final JSONObject o, final Row h) {
            final String[] labels = {
                    "Reply",
                    o.optBoolean("reposted_by_me", false) ? "Undo repost" : "Repost",
                    o.optBoolean("liked_by_me", false) ? "Unlike" : "Like",
                    o.optBoolean("bookmarked", false) ? "Remove from Saved" : "Save",
                    "Copy text",
                    "Open post" };
            new AlertDialog.Builder(MainActivity.this).setTitle("Post actions")
                    .setItems(labels, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int which) {
                            if (which == 0) {
                                quickReply(o);
                            } else if (which == 1) {
                                toggleRepost(o, h);
                            } else if (which == 2) {
                                toggleLike(o, h);
                            } else if (which == 3) {
                                toggleBookmark(o, h);
                            } else if (which == 4) {
                                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                                        .setText(str(o, "body"));
                                toast("Copied");
                            } else {
                                showPost(o, rowBack);
                            }
                        }
                    }).show();
        }

        private void toggleLike(final JSONObject o, final Row h) {
            final long id = o.optLong("id");
            final boolean want = !o.optBoolean("liked_by_me", false);
            final int before = o.optInt("like_count", 0);
            try {
                o.put("liked_by_me", want);
                o.put("like_count", before + (want ? 1 : -1));
            } catch (Exception ignore) {
            }
            bindLike(h, o);
            async(new Work() {
                public void run() throws Exception {
                    if (want) {
                        Api.like(id);
                    } else {
                        Api.unlike(id);
                    }
                }
            }, null, new Runnable() {
                public void run() {
                    try {
                        o.put("liked_by_me", !want);
                        o.put("like_count", before);
                    } catch (Exception ignore) {
                    }
                    notifyDataSetChanged();
                }
            }, status);
        }

        private void toggleRepost(final JSONObject o, final Row h) {
            final long id = o.optLong("id");
            final boolean want = !o.optBoolean("reposted_by_me", false);
            final int before = o.optInt("repost_count", 0);
            try {
                o.put("reposted_by_me", want);
                o.put("repost_count", before + (want ? 1 : -1));
            } catch (Exception ignore) {
            }
            bindLike(h, o);
            notifyDataSetChanged();
            async(new Work() {
                public void run() throws Exception {
                    if (want) {
                        Api.repost(id);
                    } else {
                        Api.unrepost(id);
                    }
                }
            }, null, new Runnable() {
                public void run() {
                    try {
                        o.put("reposted_by_me", !want);
                        o.put("repost_count", before);
                    } catch (Exception ignore) {
                    }
                    notifyDataSetChanged();
                }
            }, status);
        }

        private void toggleBookmark(final JSONObject o, final Row h) {
            final long id = o.optLong("id");
            final boolean want = !o.optBoolean("bookmarked", false);
            try {
                o.put("bookmarked", want);
            } catch (Exception ignore) {
            }
            notifyDataSetChanged();
            async(new Work() {
                public void run() throws Exception {
                    if (want) {
                        Api.bookmark(id);
                    } else {
                        Api.unbookmark(id);
                    }
                }
            }, null, new Runnable() {
                public void run() {
                    try {
                        o.put("bookmarked", !want);
                    } catch (Exception ignore) {
                    }
                    notifyDataSetChanged();
                }
            }, status);
        }

        private void quickReply(final JSONObject o) {
            final EditText in = field("Write a reply", InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Reply to @" + str(o, "username"))
                    .setView(in)
                    .setPositiveButton("Reply", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            final String t = in.getText().toString().trim();
                            if (t.length() == 0) {
                                return;
                            }
                            final long pid = o.optLong("id");
                            toast("Sending reply...");
                            async(new Work() {
                                public void run() throws Exception {
                                    Api.postFull(t, pid, null, null, null, null);
                                }
                            }, new Runnable() {
                                public void run() {
                                    toast("Reply sent.");
                                    homeLoaded = false;
                                }
                            }, null, status);
                        }
                    }).setNegativeButton("Cancel", null).show();
        }

        private void bindLike(Row h, JSONObject o) {
            boolean liked = o.optBoolean("liked_by_me", false);
            int lc = o.optInt("like_count", 0);
            h.like.setText((liked ? "Liked " : "Like ") + lc);
            h.like.setTextColor(liked ? LIKE : LAV);
        }

        public View getView(int position, View convertView, ViewGroup parent) {
            final Row h;
            View row = convertView;
            if (row == null) {
                h = new Row();
                row = buildRow(h);
                row.setTag(h);
            } else {
                h = (Row) row.getTag();
            }
            final JSONObject o = getItem(position);
            String uname = str(o, "username");
            bindAvatar(h.avatar, str(o, "avatar_path"), uname, dp(40));
            h.name.setText("@" + uname);
            h.verified.setVisibility(o.optBoolean("verified", false) ? View.VISIBLE : View.GONE);
            String when = timeAgo(str(o, "created_at"));
            if (!str(o, "edited_at").equals("")) {
                when += " (edited)";
            }
            h.time.setText(when);
            String body = str(o, "body");
            if (o.optLong("repost_of", 0) > 0) {
                String ob = str(o, "orig_body");
                if (ob.length() > 0) {
                    body = (body.length() > 0 ? body + "\n" : "")
                            + "@" + str(o, "orig_username") + ": " + ob;
                }
            }
            if (body.length() > 160) {
                body = body.substring(0, 160) + "...";
            }
            h.body.setText(body);
            h.body.setVisibility(body.length() == 0 ? View.GONE : View.VISIBLE);
            String mt = mediaTag(o);
            if (o.optLong("repost_of", 0) > 0) {
                String ou = str(o, "orig_username");
                mt = (mt.length() > 0 ? mt + "   " : "") + "repost"
                        + (ou.length() > 0 ? " of @" + ou : "");
            }
            if (o.optBoolean("has_poll", false)) {
                mt = (mt.length() > 0 ? mt + "   " : "") + "[poll]";
            }
            if (o.optInt("repost_count", 0) > 0) {
                mt = (mt.length() > 0 ? mt + "   " : "") + "reposts "
                        + o.optInt("repost_count", 0);
            }
            h.tags.setText(mt);
            h.tags.setVisibility(mt.length() == 0 ? View.GONE : View.VISIBLE);
            h.meta.setText(when + "   replies " + o.optInt("reply_count", 0) + "   views "
                    + o.optInt("views", 0));
            h.item = o;
            bindLike(h, o);
            h.like.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    toggleLike(o, h);
                }
            });
            return row;
        }
    }

    // ==================== pictures and videos ====================
    private Opener uriOpener(final Uri u) {
        return new Opener() {
            public InputStream open() throws IOException {
                return getContentResolver().openInputStream(u);
            }
        };
    }

    private Opener fileOpener(final File f) {
        return new Opener() {
            public InputStream open() throws IOException {
                return new FileInputStream(f);
            }
        };
    }

    private String pathOf(Uri u) {
        if ("file".equals(u.getScheme())) {
            return u.getPath();
        }
        Cursor c = null;
        try {
            c = getContentResolver().query(u, new String[] { MediaStore.Images.Media.DATA },
                    null, null, null);
            if (c != null && c.moveToFirst()) {
                return c.getString(0);
            }
        } catch (Exception ignore) {
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return null;
    }

    private int exifDegrees(String path) {
        if (path == null) {
            return 0;
        }
        try {
            int o = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            if (o == 6) {
                return 90;
            }
            if (o == 3) {
                return 180;
            }
            if (o == 8) {
                return 270;
            }
        } catch (Exception ignore) {
        }
        return 0;
    }

    private byte[] shrinkPhoto(Opener op, int maxSide, int quality, int degrees, boolean square)
            throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream in = op.open();
        try {
            BitmapFactory.decodeStream(in, null, o);
        } finally {
            in.close();
        }
        int big = Math.max(o.outWidth, o.outHeight);
        if (big <= 0) {
            throw new IOException("That is not a picture I can read.");
        }
        int sample = 1;
        while (big / sample > maxSide * 2) {
            sample *= 2;
        }
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        in = op.open();
        Bitmap bmp;
        try {
            bmp = BitmapFactory.decodeStream(in, null, o2);
        } finally {
            in.close();
        }
        if (bmp == null) {
            throw new IOException("That is not a picture I can read.");
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int x = 0;
        int y = 0;
        if (square) {
            int side = Math.min(w, h);
            x = (w - side) / 2;
            y = (h - side) / 2;
            w = side;
            h = side;
        }
        float scale = Math.min(1f, (float) maxSide / (float) Math.max(w, h));
        Bitmap out = bmp;
        if (scale < 1f || degrees != 0 || square) {
            Matrix m = new Matrix();
            if (scale < 1f) {
                m.postScale(scale, scale);
            }
            if (degrees != 0) {
                m.postRotate(degrees);
            }
            out = Bitmap.createBitmap(bmp, x, y, w, h, m, true);
            if (out != bmp) {
                bmp.recycle();
            }
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.JPEG, quality, bos);
        out.recycle();
        return bos.toByteArray();
    }

    // Returns {full photo, small preview} according to the photo quality setting.
    private byte[][] preparePhoto(Opener op, int degrees) throws IOException {
        byte[] thumb = shrinkPhoto(op, 640, 55, degrees, false);
        int q = Api.prefs.getInt("photoq", 1);
        byte[] full;
        if (q <= 0) {
            full = thumb;
        } else if (q == 1) {
            full = shrinkPhoto(op, 1024, 70, degrees, false);
        } else if (q == 2) {
            full = shrinkPhoto(op, 1600, 82, degrees, false);
        } else {
            full = null;
            if (degrees == 0) {
                try {
                    byte[] raw = readBytes(op, MAX_BYTES);
                    if (raw.length > 2 && (raw[0] & 0xFF) == 0xFF && (raw[1] & 0xFF) == 0xD8) {
                        full = raw;
                    }
                } catch (IOException tooBigOrUnreadable) {
                    full = null;
                }
            }
            if (full == null) {
                full = shrinkPhoto(op, 1600, 82, degrees, false);
            }
        }
        return new byte[][] { full, thumb };
    }

    private byte[] readBytes(Opener op, long max) throws IOException {
        InputStream in = op.open();
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            long total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > max) {
                    throw new IOException("That file is too big (limit " + (max / 1024 / 1024)
                            + " MB).");
                }
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        } finally {
            in.close();
        }
    }

    private Bitmap decode(byte[] data, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        int big = Math.max(o.outWidth, o.outHeight);
        int sample = 1;
        while (big / sample > maxSide * 2) {
            sample *= 2;
        }
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(data, 0, data.length, o2);
    }

    private void loadImage(final String path, final ImageView iv, final int maxSide,
            final TextView err) {
        Bitmap cached = bmpCache.get(path);
        if (cached != null) {
            iv.setImageBitmap(cached);
            iv.setVisibility(View.VISIBLE);
            return;
        }
        final Bitmap[] holder = new Bitmap[1];
        async(new Work() {
            public void run() throws Exception {
                byte[] d = Api.download(path);
                holder[0] = decode(d, maxSide);
                if (holder[0] == null) {
                    throw new Exception("Could not read that picture.");
                }
            }
        }, new Runnable() {
            public void run() {
                if (bmpCache.size() > 6) {
                    bmpCache.clear();
                }
                bmpCache.put(path, holder[0]);
                iv.setImageBitmap(holder[0]);
                iv.setVisibility(View.VISIBLE);
            }
        }, null, err);
    }

    // Loads the small preview; if an old post has none, loads the full photo instead.
    private void loadPreview(final String fullPath, final ImageView iv, final TextView err) {
        final String thumb = Api.thumbPath(fullPath);
        Bitmap cached = bmpCache.get(thumb);
        if (cached != null) {
            iv.setImageBitmap(cached);
            iv.setVisibility(View.VISIBLE);
            return;
        }
        final Bitmap[] holder = new Bitmap[1];
        async(new Work() {
            public void run() throws Exception {
                byte[] d;
                try {
                    d = Api.download(thumb);
                } catch (Exception missing) {
                    d = Api.download(fullPath);
                }
                holder[0] = decode(d, 640);
                if (holder[0] == null) {
                    throw new Exception("Could not read that picture.");
                }
            }
        }, new Runnable() {
            public void run() {
                if (bmpCache.size() > 6) {
                    bmpCache.clear();
                }
                bmpCache.put(thumb, holder[0]);
                iv.setImageBitmap(holder[0]);
                iv.setVisibility(View.VISIBLE);
            }
        }, null, err);
    }

    private void playVideo(final String path, final TextView err) {
        final File[] f = new File[1];
        err.setText("Downloading video...");
        async(new Work() {
            public void run() throws Exception {
                if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
                    throw new Exception("The SD card is not available.");
                }
                byte[] d = Api.download(path);
                File dir = new File(Environment.getExternalStorageDirectory(), "Chirp");
                dir.mkdirs();
                f[0] = new File(dir, path.endsWith(".mp4") ? "play.mp4" : "play.3gp");
                FileOutputStream out = new FileOutputStream(f[0]);
                try {
                    out.write(d);
                } finally {
                    out.close();
                }
            }
        }, new Runnable() {
            public void run() {
                err.setText("");
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(Uri.fromFile(f[0]), "video/*");
                    startActivity(i);
                } catch (Exception e) {
                    err.setText("No video player found on this phone.");
                }
            }
        }, null, err);
    }

    // Full-screen photo with zoom buttons and a Save button.
    private void showViewer(final String path, final Runnable back) {
        LinearLayout l = column();
        final TextView st = sub("Downloading the photo...", 13);
        add(l, st);
        final ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.MATRIX);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.addView(iv);
        ScrollView sv = new ScrollView(this);
        sv.addView(hs);
        l.addView(sv, fill());
        Button zoomOut = styled("Zoom -", false, 14);
        Button zoomIn = styled("Zoom +", false, 14);
        final Button save = styled("Save", true, 14);
        Button close = styled("Back", false, 14);
        LinearLayout row = rowOf();
        row.addView(zoomOut, weighted());
        row.addView(zoomIn, weighted());
        row.addView(save, weighted());
        row.addView(close, weighted());
        add(l, row);
        go(l, back);

        final byte[][] data = new byte[1][];
        final Bitmap[] base = new Bitmap[1];
        final Bitmap[] shown = new Bitmap[1];
        final int[] zoom = { 1 };
        final int screenW = getResources().getDisplayMetrics().widthPixels;

        final Runnable render = new Runnable() {
            public void run() {
                if (base[0] == null) {
                    return;
                }
                int tw = Math.min(screenW * zoom[0], 1800);
                int th = Math.round((float) base[0].getHeight() * tw / base[0].getWidth());
                Bitmap next = Bitmap.createScaledBitmap(base[0], tw, th, true);
                iv.setImageBitmap(next);
                if (shown[0] != null && shown[0] != base[0]) {
                    shown[0].recycle();
                }
                shown[0] = next;
            }
        };

        async(new Work() {
            public void run() throws Exception {
                data[0] = Api.download(path);
                base[0] = decode(data[0], 1400);
                if (base[0] == null) {
                    throw new Exception("Could not read that picture.");
                }
            }
        }, new Runnable() {
            public void run() {
                st.setText("");
                render.run();
            }
        }, null, st);

        zoomIn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (zoom[0] < 4) {
                    zoom[0]++;
                    render.run();
                }
            }
        });
        zoomOut.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (zoom[0] > 1) {
                    zoom[0]--;
                    render.run();
                }
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (data[0] == null) {
                    return;
                }
                st.setText("Saving...");
                final File[] out = new File[1];
                async(new Work() {
                    public void run() throws Exception {
                        if (!Environment.MEDIA_MOUNTED.equals(
                                Environment.getExternalStorageState())) {
                            throw new Exception("The SD card is not available.");
                        }
                        File dir = new File(Environment.getExternalStorageDirectory(), "Chirp");
                        dir.mkdirs();
                        out[0] = new File(dir, "chirp_" + System.currentTimeMillis() + ".jpg");
                        FileOutputStream fo = new FileOutputStream(out[0]);
                        try {
                            fo.write(data[0]);
                        } finally {
                            fo.close();
                        }
                    }
                }, new Runnable() {
                    public void run() {
                        st.setText("Saved to the Chirp folder.");
                        try {
                            MediaScannerConnection.scanFile(MainActivity.this,
                                    new String[] { out[0].getAbsolutePath() }, null, null);
                        } catch (Exception ignore) {
                        }
                    }
                }, null, st);
            }
        });
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                back.run();
            }
        });
    }

    private void pickPhoto(int req) {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(Intent.createChooser(i, "Choose a picture"), req);
        } catch (Exception e) {
            toast("No gallery app found on this phone.");
        }
    }

    private void takePhoto() {
        if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
            toast("The SD card is not available.");
            return;
        }
        try {
            camFile = new File(Environment.getExternalStorageDirectory(), "chirp_cam.jpg");
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, Uri.fromFile(camFile));
            startActivityForResult(i, REQ_CAMERA);
        } catch (Exception e) {
            toast("No camera app found on this phone.");
        }
    }

    private void recordVideo() {
        try {
            Intent i = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
            i.putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 0);
            i.putExtra(MediaStore.EXTRA_DURATION_LIMIT, 20);
            i.putExtra(MediaStore.EXTRA_SIZE_LIMIT, 4L * 1024L * 1024L);
            startActivityForResult(i, REQ_VIDEO);
        } catch (Exception e) {
            toast("No video recorder found on this phone.");
        }
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK) {
            return;
        }
        final TextView err = pickErr;
        if (req == REQ_PHOTO || req == REQ_CAMERA) {
            final Opener op;
            final String path;
            if (req == REQ_CAMERA) {
                if (camFile == null) {
                    return;
                }
                op = fileOpener(camFile);
                path = camFile.getAbsolutePath();
            } else {
                if (data == null || data.getData() == null) {
                    return;
                }
                Uri u = data.getData();
                op = uriOpener(u);
                path = pathOf(u);
            }
            if (err != null) {
                err.setText("Preparing the picture...");
            }
            async(new Work() {
                public void run() throws Exception {
                    byte[][] pair = preparePhoto(op, exifDegrees(path));
                    pendingData = pair[0];
                    pendingThumb = pair[1];
                    pendingType = "photo";
                    pendingExt = "jpg";
                    pendingMime = "image/jpeg";
                }
            }, new Runnable() {
                public void run() {
                    if (err != null) {
                        err.setText("");
                    }
                    showAttachment();
                }
            }, null, err);
        } else if (req == REQ_VIDEO) {
            if (data == null || data.getData() == null) {
                return;
            }
            final Uri u = data.getData();
            if (err != null) {
                err.setText("Preparing the video...");
            }
            async(new Work() {
                public void run() throws Exception {
                    byte[] b = readBytes(uriOpener(u), MAX_BYTES);
                    String mime = getContentResolver().getType(u);
                    boolean mp4 = mime != null && mime.indexOf("mp4") >= 0;
                    pendingData = b;
                    pendingThumb = null;
                    pendingType = "video";
                    pendingExt = mp4 ? "mp4" : "3gp";
                    pendingMime = mp4 ? "video/mp4" : "video/3gpp";
                }
            }, new Runnable() {
                public void run() {
                    if (err != null) {
                        err.setText("");
                    }
                    showAttachment();
                }
            }, null, err);
        } else if (req == REQ_AVATAR) {
            if (data == null || data.getData() == null) {
                return;
            }
            final Uri u = data.getData();
            final Runnable done = pickDone;
            if (err != null) {
                err.setText("Uploading your picture...");
            }
            final boolean forCover = coverPick;
            coverPick = false;
            async(new Work() {
                public void run() throws Exception {
                    if (forCover) {
                        byte[] b = shrinkPhoto(uriOpener(u), 900, 72, exifDegrees(pathOf(u)), false);
                        String path = Api.upload(b, "jpg", "image/jpeg");
                        Api.setCover(path);
                    } else {
                        byte[] b = shrinkPhoto(uriOpener(u), 200, 70, exifDegrees(pathOf(u)), true);
                        String path = Api.upload(b, "jpg", "image/jpeg");
                        Api.setAvatar(path);
                    }
                }
            }, done, null, err);
        } else if (req == REQ_CHAT_PHOTO) {
            if (data == null || data.getData() == null) {
                return;
            }
            final Uri u = data.getData();
            final Runnable done = pickDone;
            if (err != null) {
                err.setText("Sending the photo...");
            }
            async(new Work() {
                public void run() throws Exception {
                    byte[] b = shrinkPhoto(uriOpener(u), 1024, 72, exifDegrees(pathOf(u)), false);
                    String path = Api.upload(b, "jpg", "image/jpeg");
                    Api.sendMessage(chatPhotoPeer, "[image] " + path);
                }
            }, done, null, err);
        }
    }

    private void showAttachment() {
        if (attachLabel == null) {
            return;
        }
        if (pendingData == null) {
            attachLabel.setText("");
            attachLabel.setOnClickListener(null);
            return;
        }
        attachLabel.setText("Attached " + pendingType + " (" + (pendingData.length / 1024)
                + " KB). Tap here to remove it.");
        attachLabel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pendingData = null;
                pendingThumb = null;
                showAttachment();
            }
        });
    }

    // ==================== drafts ====================
    private ArrayList<String> loadDrafts() {
        ArrayList<String> out = new ArrayList<String>();
        try {
            JSONArray a = new JSONArray(Api.prefs.getString("drafts", "[]"));
            for (int i = 0; i < a.length(); i++) {
                out.add(a.getString(i));
            }
        } catch (Exception ignore) {
        }
        return out;
    }

    private void saveDrafts(ArrayList<String> list) {
        JSONArray a = new JSONArray();
        for (int i = 0; i < list.size(); i++) {
            a.put(list.get(i));
        }
        Api.prefs.edit().putString("drafts", a.toString()).commit();
    }

    private void draftsDialog(final EditText compose) {
        final ArrayList<String> drafts = loadDrafts();
        String[] labels = new String[drafts.size() + 1];
        labels[0] = "+ Save what I wrote as a draft";
        for (int i = 0; i < drafts.size(); i++) {
            String d = drafts.get(i).replace('\n', ' ');
            labels[i + 1] = d.length() > 40 ? d.substring(0, 40) + "..." : d;
        }
        new AlertDialog.Builder(this).setTitle("Drafts")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            String t = compose.getText().toString().trim();
                            if (t.length() == 0) {
                                toast("Write something first.");
                                return;
                            }
                            drafts.add(0, t);
                            while (drafts.size() > 20) {
                                drafts.remove(drafts.size() - 1);
                            }
                            saveDrafts(drafts);
                            compose.setText("");
                            toast("Draft saved.");
                        } else {
                            compose.setText(drafts.get(which - 1));
                            drafts.remove(which - 1);
                            saveDrafts(drafts);
                        }
                    }
                }).show();
    }

    // ==================== undo for deleting a post ====================
    private void flushPendingDelete() {
        if (delRunnable != null) {
            handler.removeCallbacks(delRunnable);
            Runnable r = delRunnable;
            delRunnable = null;
            r.run();
        }
    }

    private void deleteWithUndo(final JSONObject p) {
        flushPendingDelete();
        final long id = p.optLong("id");
        delPost = p;
        delIndex = posts.indexOf(p);
        if (delIndex >= 0) {
            posts.remove(delIndex);
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        delRunnable = new Runnable() {
            public void run() {
                delPost = null;
                delRunnable = null;
                refreshUndoBar();
                async(new Work() {
                    public void run() throws Exception {
                        Api.deletePost(id);
                    }
                }, null, null, null);
            }
        };
        handler.postDelayed(delRunnable, 5000);
        refreshUndoBar();
    }

    private void undoDelete() {
        if (delRunnable == null || delPost == null) {
            return;
        }
        handler.removeCallbacks(delRunnable);
        delRunnable = null;
        int at = delIndex >= 0 ? Math.min(delIndex, posts.size()) : 0;
        posts.add(at, delPost);
        delPost = null;
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        refreshUndoBar();
    }

    private void refreshUndoBar() {
        if (undoBar == null) {
            return;
        }
        undoBar.setVisibility(delPost != null ? View.VISIBLE : View.GONE);
    }

    // ==================== log in / create account ====================
    private void showLogin() {
        LinearLayout l = column();
        add(l, title("Chirp"));
        add(l, sub("Log in to continue", 14));
        final EditText user = field("Username or email",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        user.setText(Api.prefs.getString("last_user", ""));
        final EditText pass = field("Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        CheckBox show = checkbox("Show password");
        show.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) {
                pass.setTransformationMethod(on ? HideReturnsTransformationMethod.getInstance()
                        : PasswordTransformationMethod.getInstance());
            }
        });
        final TextView msg = text("", 14);
        msg.setTextColor(LIKE);
        final Button login = button("Log in");
        final Button toReg = button2("Create a new account");
        add(l, user);
        add(l, pass);
        add(l, show);
        add(l, login);
        add(l, toReg);
        add(l, msg);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(l);
        go(sv, null);

        login.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String id = user.getText().toString().trim();
                String p = pass.getText().toString();
                if (id.length() == 0 || p.length() == 0) {
                    msg.setText("Enter your username and password.");
                    return;
                }
                msg.setTextColor(SUB);
                msg.setText("Logging in (takes a few seconds)...");
                runAuth(false, id, p, "", msg, login, toReg);
            }
        });
        toReg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showRegister();
            }
        });
    }

    private void showRegister() {
        LinearLayout l = column();
        add(l, title("Create account"));
        add(l, sub("Pick a username (3 to 20 letters, numbers or underscores) and a password "
                + "(at least 6 characters). The email is optional and stays private.", 13));
        final EditText user = field("Username",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        final EditText pass = field("Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText pass2 = field("Repeat password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText email = field("Email (optional)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        CheckBox show = checkbox("Show passwords");
        show.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) {
                TransformationMethod tm = on ? HideReturnsTransformationMethod.getInstance()
                        : PasswordTransformationMethod.getInstance();
                pass.setTransformationMethod(tm);
                pass2.setTransformationMethod(tm);
            }
        });
        final CheckBox agree = checkbox("I have read and agree to the rules");
        Button rules = button2("Read the rules");
        final TextView msg = text("", 14);
        msg.setTextColor(LIKE);
        final Button create = button("Create account");
        final Button toLogin = button2("I already have an account");
        add(l, user);
        add(l, pass);
        add(l, pass2);
        add(l, email);
        add(l, show);
        add(l, rules);
        add(l, agree);
        add(l, create);
        add(l, toLogin);
        add(l, msg);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(l);
        go(sv, new Runnable() {
            public void run() {
                showLogin();
            }
        });

        rules.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Chirp rules")
                        .setMessage(RULES).setPositiveButton("OK", null).show();
            }
        });
        create.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String u = user.getText().toString().trim().toLowerCase();
                String p = pass.getText().toString();
                String contact = email.getText().toString().trim();
                msg.setTextColor(LIKE);
                if (!u.matches("[a-z0-9_]{3,20}")) {
                    msg.setText("Username: 3 to 20 letters, numbers or underscores.");
                    return;
                }
                if (p.length() < 6) {
                    msg.setText("Password must be at least 6 characters.");
                    return;
                }
                if (!p.equals(pass2.getText().toString())) {
                    msg.setText("The two passwords are not the same.");
                    return;
                }
                if (contact.length() > 0 && contact.indexOf('@') < 0) {
                    msg.setText("That email does not look right. Leave it empty or fix it.");
                    return;
                }
                if (!agree.isChecked()) {
                    msg.setText("Please read and agree to the rules first.");
                    return;
                }
                msg.setTextColor(SUB);
                msg.setText("Creating your account (takes a few seconds)...");
                runAuth(true, u, p, contact, msg, create, toLogin);
            }
        });
        toLogin.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showLogin();
            }
        });
    }

    private void runAuth(final boolean create, final String id, final String p,
            final String contact, final TextView msg, final Button b1, final Button b2) {
        b1.setEnabled(false);
        b2.setEnabled(false);
        async(new Work() {
            public void run() throws Exception {
                if (create) {
                    Api.signUp(id, p, contact);
                } else {
                    Api.signIn(id, p);
                }
                Api.prefs.edit().putString("last_user", id).commit();
            }
        }, new Runnable() {
            public void run() {
                homeLoaded = false;
                showHome();
            }
        }, new Runnable() {
            public void run() {
                msg.setTextColor(LIKE);
                b1.setEnabled(true);
                b2.setEnabled(true);
            }
        }, msg);
    }

    // ==================== home timeline ====================
    private String feedView() {
        return timeline == 1 ? "post_feed_following" : "post_feed";
    }

    private String feedFilter() {
        String f = "parent_id=is.null";
        if (timeline == 2) {
            return f + "&media_path=not.is.null&order=created_at.desc";
        }
        if (timeline == 3) {
            return f + "&order=like_count.desc,created_at.desc";
        }
        return f + "&order=created_at.desc";
    }

    private String emptyMessage() {
        if (timeline == 1) {
            return "Nothing here yet. Follow some people (try the Search tab).";
        }
        if (timeline == 2) {
            return "No photos or videos yet.";
        }
        return "No posts yet. Be the first!";
    }

    private void showBanner() {
        if (banner == null) {
            return;
        }
        String msg = "";
        if (!online()) {
            msg = "No internet connection. Check your Wi-Fi or mobile data.";
        } else if (updateNote.length() > 0) {
            msg = updateNote;
        }
        banner.setText(msg);
        banner.setVisibility(msg.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private void checkVersion() {
        if (versionChecked) {
            return;
        }
        versionChecked = true;
        final String[][] box = new String[1][];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.latestVersion();
            }
        }, new Runnable() {
            public void run() {
                try {
                    if (Integer.parseInt(box[0][0]) > Api.VERSION_CODE) {
                        updateNote = "New version " + box[0][1]
                                + " is available. Get it from the Chirp releases page.";
                        showBanner();
                    }
                } catch (Exception ignore) {
                }
            }
        }, null, null);
    }

    private void showHome() {
        LinearLayout l = column();
        banner = text("", 13);
        banner.setTextColor(0xFFFFFFFF);
        banner.setBackgroundDrawable(box(0xFFCC3F80, 8));
        banner.setPadding(dp(10), dp(6), dp(10), dp(6));
        banner.setVisibility(View.GONE);
        add(l, banner);

        LinearLayout top = rowOf();
        TextView logo = title("Chirp");
        logo.setTextSize(22);
        top.addView(logo, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final Button tl = small(TIMELINES[timeline], false);
        Button refresh = small("Refresh", false);
        top.addView(tl, wrapLp());
        top.addView(refresh, wrapLp());
        l.addView(top, new LinearLayout.LayoutParams(MATCH, WRAP));

        // Compact post bar. Tap it to open the full editor.
        LinearLayout quick = rowOf();
        TextView quickHint = text("What's new?", textSize());
        quickHint.setTextColor(SUB);
        quickHint.setBackgroundDrawable(box(CARD, 20));
        quickHint.setPadding(dp(14), dp(10), dp(14), dp(10));
        final Button quickPost = small("Post", true);
        quick.addView(quickHint, new LinearLayout.LayoutParams(0, WRAP, 1f));
        quick.addView(quickPost, wrapLp());
        add(l, quick);
        View.OnClickListener openCompose = new View.OnClickListener() {
            public void onClick(View v) {
                showCompose();
            }
        };
        quickHint.setOnClickListener(openCompose);
        quickPost.setOnClickListener(openCompose);

        // More shortcuts in two fixed rows, so nothing is cut off on 320px screens.
        LinearLayout chips1 = rowOf();
        LinearLayout chips2 = rowOf();
        notifChip = small("Notifications", false);
        msgChip = small("Messages", false);
        Button savedChip = small("Saved", false);
        reqChip = small("Requests", false);
        reqChip.setVisibility(View.GONE);
        adminChip = small("Admin", false);
        adminChip.setVisibility(View.GONE);
        Button[] chipArr = { notifChip, msgChip, savedChip, reqChip, adminChip };
        for (int i = 0; i < chipArr.length; i++) {
            Button cb = chipArr[i];
            cb.setTextSize(11);
            cb.setSingleLine(true);
            cb.setPadding(dp(6), dp(5), dp(6), dp(5));
            if (i < 3) {
                chips1.addView(cb, wrapLp());
            } else {
                chips2.addView(cb, wrapLp());
            }
        }
        l.addView(chips1, new LinearLayout.LayoutParams(MATCH, WRAP));
        l.addView(chips2, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout statusRow = rowOf();
        spinner = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        spinner.setVisibility(View.GONE);
        status = statusText();
        statusRow.addView(spinner, new LinearLayout.LayoutParams(dp(18), dp(18)));
        statusRow.addView(status, wrapLp());
        l.addView(statusRow, new LinearLayout.LayoutParams(MATCH, WRAP));

        final ListView list = styledList();
        moreBtn = styled("Load more", false, 14);
        list.addFooterView(moreBtn);
        adapter = new PostAdapter(posts);
        list.setAdapter(adapter);
        l.addView(list, fill());
        undoBar = text("Post deleted. Tap here to undo.", 14);
        undoBar.setBackgroundDrawable(box(CARD2, 8));
        undoBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        undoBar.setTextColor(LAV);
        undoBar.setVisibility(View.GONE);
        undoBar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                undoDelete();
            }
        });
        add(l, undoBar);
        screen(l, 0, null);
        showBanner();
        refreshUndoBar();
        refreshUnread();
        checkAdmin();

        moreBtn.setVisibility(hasMore ? View.VISIBLE : View.GONE);
        boolean stale = System.currentTimeMillis() - homeLoadedAt > 60000L;
        if (!homeLoaded || stale) {
            refreshFeed(true);
        } else {
            status.setText(posts.size() == 0 ? emptyMessage() : "");
            list.setSelection(homeFirst);
        }

        tl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Timeline")
                        .setItems(TIMELINES, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int which) {
                                timeline = which;
                                Api.prefs.edit().putInt("timeline", which).commit();
                                tl.setText(TIMELINES[which]);
                                refreshFeed(true);
                            }
                        }).show();
            }
        });
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                refreshFeed(true);
            }
        });
        moreBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                refreshFeed(false);
            }
        });
        notifChip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showAlerts();
            }
        });
        msgChip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showMessages();
            }
        });
        savedChip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showSaved();
            }
        });
        reqChip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showRequests();
            }
        });
        adminChip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showAdmin();
            }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < posts.size()) {
                    homeFirst = list.getFirstVisiblePosition();
                    showPost(posts.get(position), toHome);
                }
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position,
                    long id) {
                if (position >= 0 && position < posts.size()) {
                    rowMenu(posts.get(position));
                }
                return true;
            }
        });
    }

    // Writing a post gets its own screen, so the timeline can use the whole display.
    private void showCompose() {
        showComposeIn(0, toHome);
    }

    private void showComposeIn(final long communityId, final Runnable backTo) {
        LinearLayout l = column();
        LinearLayout top = rowOf();
        TextView heading = title("New post");
        heading.setTextSize(22);
        top.addView(heading, new LinearLayout.LayoutParams(0, WRAP, 1f));
        Button cancel = small("Cancel", false);
        top.addView(cancel, wrapLp());
        l.addView(top, new LinearLayout.LayoutParams(MATCH, WRAP));

        final EditText compose = multiline("What's happening? (up to 1000 characters)", 1000);
        compose.setMinLines(3);
        compose.setText(Api.prefs.getString("draft_cur", ""));
        add(l, compose);
        final TextView counter = sub(compose.getText().length() + "/1000", 11);
        counter.setGravity(Gravity.RIGHT);
        add(l, counter);
        final LinearLayout mentionBox = rowOf();
        mentionBox.setVisibility(View.GONE);
        add(l, mentionBox);
        attachLabel = statusText();
        attachLabel.setTextSize(12);
        add(l, attachLabel);

        LinearLayout row = rowOf();
        Button photo = styled("Photo", false, 13);
        Button camera = styled("Camera", false, 13);
        Button video = styled("Video", false, 13);
        row.addView(photo, weighted());
        row.addView(camera, weighted());
        row.addView(video, weighted());
        add(l, row);
        LinearLayout rowB = rowOf();
        Button audio = styled("Audio", false, 13);
        Button poll = styled("Poll", false, 13);
        Button drafts = styled("Drafts", false, 13);
        rowB.addView(audio, weighted());
        rowB.addView(poll, weighted());
        rowB.addView(drafts, weighted());
        add(l, rowB);
        final TextView pollNote = sub("", 12);
        pollNote.setVisibility(View.GONE);
        add(l, pollNote);
        if (communityId > 0) {
            poll.setVisibility(View.GONE);
        }
        final Button post = styled("Post", true, 16);
        LinearLayout.LayoutParams postLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        postLp.setMargins(dp(3), dp(10), dp(3), dp(4));
        l.addView(post, postLp);
        final TextView cstatus = statusText();
        add(l, cstatus);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(l);
        screen(sv, 0, backTo);
        showAttachment();

        compose.addTextChangedListener(new TextWatcher() {
            private Runnable pending;

            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                counter.setText(s.length() + "/1000");
                Api.prefs.edit().putString("draft_cur", s.toString()).commit();
                String t = s.toString();
                int pos = compose.getSelectionStart();
                if (pos < 0 || pos > t.length()) {
                    pos = t.length();
                }
                String before = t.substring(0, pos);
                final int at = before.lastIndexOf('@');
                String token = null;
                if (at >= 0 && (at == 0 || Character.isWhitespace(before.charAt(at - 1)))) {
                    String cand = before.substring(at + 1);
                    if (cand.matches("[A-Za-z0-9_]{1,20}")) {
                        token = cand.toLowerCase();
                    }
                }
                if (pending != null) {
                    handler.removeCallbacks(pending);
                }
                if (token == null) {
                    mentionBox.setVisibility(View.GONE);
                    return;
                }
                final String tok = token;
                pending = new Runnable() {
                    public void run() {
                        final JSONArray[] box = new JSONArray[1];
                        async(new Work() {
                            public void run() throws Exception {
                                box[0] = Api.search(tok);
                            }
                        }, new Runnable() {
                            public void run() {
                                mentionBox.removeAllViews();
                                try {
                                    for (int i = 0; i < box[0].length() && i < 3; i++) {
                                        final String name = box[0].getJSONObject(i)
                                                .getString("username");
                                        Button b = styled("@" + name, false, 12);
                                        b.setOnClickListener(new View.OnClickListener() {
                                            public void onClick(View v) {
                                                String cur = compose.getText().toString();
                                                int p = Math.min(compose.getSelectionStart(),
                                                        cur.length());
                                                if (p < at) {
                                                    p = cur.length();
                                                }
                                                String next = cur.substring(0, at) + "@" + name
                                                        + " " + cur.substring(p);
                                                compose.setText(next);
                                                compose.setSelection(Math.min(next.length(),
                                                        at + name.length() + 2));
                                                mentionBox.setVisibility(View.GONE);
                                            }
                                        });
                                        mentionBox.addView(b, weighted());
                                    }
                                } catch (Exception ignore) {
                                }
                                mentionBox.setVisibility(mentionBox.getChildCount() > 0
                                        ? View.VISIBLE : View.GONE);
                            }
                        }, null, null);
                    }
                };
                handler.postDelayed(pending, 450);
            }
        });

        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                backTo.run();
            }
        });
        photo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = cstatus;
                pickPhoto(REQ_PHOTO);
            }
        });
        camera.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = cstatus;
                takePhoto();
            }
        });
        video.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = cstatus;
                recordVideo();
            }
        });
        drafts.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                draftsDialog(compose);
            }
        });

        final ArrayList<String> pollList = new ArrayList<String>();
        poll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                LinearLayout box = new LinearLayout(MainActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding(dp(10), dp(10), dp(10), dp(10));
                final EditText[] fs = new EditText[4];
                for (int i = 0; i < 4; i++) {
                    fs[i] = field("Option " + (i + 1), InputType.TYPE_CLASS_TEXT);
                    fs[i].setFilters(new InputFilter[] { new InputFilter.LengthFilter(80) });
                    box.addView(fs[i], new LinearLayout.LayoutParams(MATCH, WRAP));
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Poll: 2 to 4 options (leave extra empty)")
                        .setView(box)
                        .setPositiveButton("Use poll", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                pollList.clear();
                                for (int i = 0; i < 4; i++) {
                                    String o = fs[i].getText().toString().trim();
                                    if (o.length() > 0) {
                                        pollList.add(o);
                                    }
                                }
                                if (pollList.size() < 2) {
                                    pollList.clear();
                                    pollNote.setText("A poll needs at least 2 options.");
                                } else {
                                    String s = "Poll: ";
                                    for (int i = 0; i < pollList.size(); i++) {
                                        s += (i > 0 ? " | " : "") + pollList.get(i);
                                    }
                                    pollNote.setText(s);
                                }
                                pollNote.setVisibility(View.VISIBLE);
                            }
                        }).setNegativeButton("Cancel", null).show();
            }
        });
        audio.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                recChat = false;
                toggleRecord(audio, cstatus);
            }
        });

        post.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = compose.getText().toString().trim();
                final ArrayList<String> pl = new ArrayList<String>(pollList);
                if (pl.size() > 0 && pendingData == null) {
                    if (t.length() == 0) {
                        cstatus.setText("Write a question for your poll first.");
                        return;
                    }
                    post.setEnabled(false);
                    cstatus.setText("Posting poll...");
                    async(new Work() {
                        public void run() throws Exception {
                            Api.createPoll(t, pl);
                        }
                    }, new Runnable() {
                        public void run() {
                            Api.prefs.edit().putString("draft_cur", "").commit();
                            pollList.clear();
                            homeLoaded = false;
                            backTo.run();
                        }
                    }, new Runnable() {
                        public void run() {
                            post.setEnabled(true);
                        }
                    }, cstatus);
                    return;
                }
                if (t.length() == 0 && pendingData == null) {
                    return;
                }
                final byte[] data = pendingData;
                final byte[] thumb = pendingThumb;
                final String type = pendingType;
                final String ext = pendingExt;
                final String mime = pendingMime;
                post.setEnabled(false);
                cstatus.setText(data != null ? "Uploading (this can take a while)..."
                        : "Posting...");
                async(new Work() {
                    public void run() throws Exception {
                        String mp = null;
                        if (data != null) {
                            if (thumb != null) {
                                mp = Api.uploadPhoto(data, thumb);
                            } else if ("audio".equals(type)) {
                                mp = Api.uploadAudio(data);
                            } else {
                                mp = Api.upload(data, ext, mime);
                            }
                        }
                        Api.postFull(t, 0, mp, data != null ? type : null,
                                communityId > 0 ? Long.valueOf(communityId) : null, null);
                    }
                }, new Runnable() {
                    public void run() {
                        Api.prefs.edit().putString("draft_cur", "").commit();
                        pendingData = null;
                        pendingThumb = null;
                        homeLoaded = false;
                        backTo.run();
                    }
                }, new Runnable() {
                    public void run() {
                        post.setEnabled(true);
                    }
                }, cstatus);
            }
        });
    }

    private void refreshFeed(final boolean reset) {
        final int off = reset ? 0 : posts.size();
        status.setText("Loading...");
        spinner.setVisibility(View.VISIBLE);
        showBanner();
        final JSONArray[] box = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.feed(feedView(), feedFilter(), PAGE, off);
            }
        }, new Runnable() {
            public void run() {
                fillPosts(box[0], reset, posts);
                hasMore = box[0].length() >= PAGE;
                moreBtn.setVisibility(hasMore ? View.VISIBLE : View.GONE);
                adapter.notifyDataSetChanged();
                homeLoaded = true;
                homeLoadedAt = System.currentTimeMillis();
                spinner.setVisibility(View.GONE);
                status.setText(posts.size() == 0 ? emptyMessage() : "");
                showBanner();
                checkVersion();
            }
        }, new Runnable() {
            public void run() {
                spinner.setVisibility(View.GONE);
                showBanner();
            }
        }, status);
    }

    private void rowMenu(final JSONObject p) {
        final boolean mine = str(p, "username").equals(Api.username);
        String[] opts = mine ? new String[] { "Copy text", "Open profile", "Delete post" }
                : new String[] { "Copy text", "Open profile" };
        new AlertDialog.Builder(this).setItems(opts, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                if (which == 0) {
                    ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                            .setText(str(p, "body"));
                    toast("Copied");
                } else if (which == 1) {
                    showProfile(str(p, "username"), toHome);
                } else {
                    deleteWithUndo(p);
                }
            }
        }).show();
    }

    // ==================== one post ====================
    private void showPeople(final String title, final Loader loader, final Runnable returnTo,
            final TextView err) {
        final ArrayList<String> out = new ArrayList<String>();
        err.setText("Loading...");
        async(new Work() {
            public void run() throws Exception {
                out.addAll(loader.load());
            }
        }, new Runnable() {
            public void run() {
                err.setText("");
                if (out.size() == 0) {
                    toast("Nobody yet.");
                    return;
                }
                final String[] arr = out.toArray(new String[out.size()]);
                new AlertDialog.Builder(MainActivity.this).setTitle(title)
                        .setItems(arr, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int which) {
                                showProfile(arr[which], returnTo);
                            }
                        }).show();
            }
        }, null, err);
    }

    private void showPost(final JSONObject p, final Runnable back) {
        if (p.optLong("repost_of", 0) > 0) {
            final long origId = p.optLong("orig_id", 0);
            final String reposter = str(p, "username");
            if (origId > 0) {
                new Thread(new Runnable() {
                    public void run() {
                        final JSONObject[] box = new JSONObject[1];
                        try {
                            box[0] = Api.getPost(origId);
                        } catch (Exception ignore) {
                        }
                        runOnUiThread(new Runnable() {
                            public void run() {
                                if (box[0] != null) {
                                    showPostMain(box[0], back, "Reposted by @" + reposter);
                                } else {
                                    showPostMain(p, back, null);
                                }
                            }
                        });
                    }
                }).start();
                return;
            }
        }
        showPostMain(p, back, null);
    }

    private void showPostMain(final JSONObject p, final Runnable back, final String note) {
        final long id = p.optLong("id");
        final String author = str(p, "username");
        final boolean mine = author.equals(Api.username);
        final boolean[] liked = { p.optBoolean("liked_by_me", false) };
        final int[] likes = { p.optInt("like_count", 0) };
        final String mpath = str(p, "media_path");
        final String mtype = str(p, "media_type");
        final Runnable reopen = new Runnable() {
            public void run() {
                showPost(p, back);
            }
        };

        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setPadding(dp(2), dp(2), dp(2), dp(2));

        LinearLayout who = rowOf();
        ImageView av = new ImageView(this);
        bindAvatar(av, str(p, "avatar_path"), author, dp(44));
        who.addView(av, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout whoText = new LinearLayout(this);
        whoText.setOrientation(LinearLayout.VERTICAL);
        whoText.setPadding(dp(10), 0, 0, 0);
        LinearLayout nameRow = rowOf();
        TextView nm = text("@" + author, 16);
        nm.setTypeface(null, Typeface.BOLD);
        nameRow.addView(nm, wrapLp());
        if (p.optBoolean("verified", false)) {
            nameRow.addView(tag("verified", 0xFF4EA8FF), wrapLp());
        }
        whoText.addView(nameRow);
        String when = timeAgo(str(p, "created_at"));
        if (!str(p, "edited_at").equals("")) {
            when += " (edited)";
        }
        whoText.addView(sub(when + "   views " + p.optInt("views", 0), 12));
        who.addView(whoText, new LinearLayout.LayoutParams(0, WRAP, 1f));
        if (note != null) {
            add(h, sub(note, 12));
        }
        add(h, who);

        final TextView bodyView = text("", textSize() + 4);
        bodyView.setText(linkify(str(p, "body"), reopen));
        bodyView.setMovementMethod(LinkMovementMethod.getInstance());
        add(h, bodyView);
        final TextView st = statusText();

        if (mtype.equals("photo")) {
            final ImageView iv = imageView();
            add(h, iv);
            if (lowData()) {
                final Button load = styled("Load photo", false, 14);
                add(h, load);
                load.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        load.setVisibility(View.GONE);
                        loadPreview(mpath, iv, st);
                    }
                });
            } else {
                loadPreview(mpath, iv, st);
            }
            Button full = styled("View full photo", false, 14);
            add(h, full);
            full.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    showViewer(mpath, reopen);
                }
            });
        } else if (mtype.equals("video")) {
            Button play = styled("Play video", true, 15);
            add(h, play);
            play.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    playVideo(mpath, st);
                }
            });
        } else if (mtype.equals("audio")) {
            Button play = styled("Play voice note", true, 15);
            add(h, play);
            play.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    playAudio(mpath, st);
                }
            });
        }

        if (p.optBoolean("has_poll", false)) {
            LinearLayout pollBox = new LinearLayout(this);
            pollBox.setOrientation(LinearLayout.VERTICAL);
            add(h, pollBox);
            loadPoll(id, pollBox, st, reopen);
        }

        final Button like = styled("", false, 14);
        final Runnable relabel = new Runnable() {
            public void run() {
                like.setText((liked[0] ? "Unlike" : "Like") + " (" + likes[0] + ")");
                like.setTextColor(liked[0] ? LIKE : LAV);
            }
        };
        relabel.run();
        Button profile = styled("Profile", false, 14);
        LinearLayout row1 = rowOf();
        row1.addView(like, weighted());
        row1.addView(profile, weighted());
        add(h, row1);

        Button copy = styled("Copy text", false, 14);
        Button backBtn = styled("Back", false, 14);
        LinearLayout row2 = rowOf();
        row2.addView(copy, weighted());
        row2.addView(backBtn, weighted());
        add(h, row2);

        final Button repostB = styled("", false, 14);
        final Button saveB = styled("", false, 14);
        final boolean[] reposted = { p.optBoolean("reposted_by_me", false) };
        final int[] reposts = { p.optInt("repost_count", 0) };
        final Runnable relabelRepost = new Runnable() {
            public void run() {
                repostB.setText((reposted[0] ? "Undo repost" : "Repost") + " (" + reposts[0]
                        + ")");
                repostB.setTextColor(reposted[0] ? ACCENT : LAV);
            }
        };
        relabelRepost.run();
        final boolean[] saved = { false };
        final Runnable relabelSave = new Runnable() {
            public void run() {
                saveB.setText(saved[0] ? "Saved" : "Save");
                saveB.setTextColor(saved[0] ? ACCENT : LAV);
            }
        };
        relabelSave.run();
        Button reportB = styled("Report", false, 14);
        reportB.setVisibility(mine ? View.GONE : View.VISIBLE);
        LinearLayout rowR = rowOf();
        rowR.addView(repostB, weighted());
        rowR.addView(saveB, weighted());
        add(h, rowR);
        if (!mine) {
            add(h, reportB);
        }

        repostB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final boolean want = !reposted[0];
                repostB.setEnabled(false);
                st.setText(want ? "Reposting..." : "Removing your repost...");
                async(new Work() {
                    public void run() throws Exception {
                        if (want) {
                            Api.repost(id);
                        } else {
                            Api.unrepost(id);
                        }
                    }
                }, new Runnable() {
                    public void run() {
                        reposted[0] = want;
                        reposts[0] += want ? 1 : -1;
                        if (reposts[0] < 0) {
                            reposts[0] = 0;
                        }
                        relabelRepost.run();
                        repostB.setEnabled(true);
                        st.setText("");
                        homeLoaded = false;
                    }
                }, new Runnable() {
                    public void run() {
                        repostB.setEnabled(true);
                    }
                }, st);
            }
        });
        saveB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final boolean want = !saved[0];
                saveB.setEnabled(false);
                async(new Work() {
                    public void run() throws Exception {
                        if (want) {
                            Api.bookmark(id);
                        } else {
                            Api.unbookmark(id);
                        }
                    }
                }, new Runnable() {
                    public void run() {
                        saved[0] = want;
                        relabelSave.run();
                        saveB.setEnabled(true);
                        toast(want ? "Saved. Find it under Saved." : "Removed from Saved.");
                    }
                }, new Runnable() {
                    public void run() {
                        saveB.setEnabled(true);
                    }
                }, st);
            }
        });
        reportB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                reportDialog(Long.valueOf(id), null, st);
            }
        });
        async(new Work() {
            public void run() throws Exception {
                final boolean b = Api.isBookmarked(id);
                runOnUiThread(new Runnable() {
                    public void run() {
                        saved[0] = b;
                        relabelSave.run();
                    }
                });
            }
        }, null, null, null);

        if (mine) {
            LinearLayout row3 = rowOf();
            final boolean canEdit = ageMinutes(str(p, "created_at")) < 15;
            Button edit = styled(canEdit ? "Edit" : "Edit (locked)", false, 13);
            edit.setEnabled(canEdit);
            final Button pin = styled("Pin", false, 13);
            Button del = styled("Delete", false, 13);
            row3.addView(edit, weighted());
            row3.addView(pin, weighted());
            row3.addView(del, weighted());
            add(h, row3);

            edit.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    final EditText et = multiline("Your post", 1000);
                    et.setText(str(p, "body"));
                    LinearLayout box = new LinearLayout(MainActivity.this);
                    box.setPadding(dp(10), dp(10), dp(10), dp(10));
                    box.addView(et, new LinearLayout.LayoutParams(MATCH, WRAP));
                    new AlertDialog.Builder(MainActivity.this).setTitle("Edit post").setView(box)
                            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    final String nt = et.getText().toString().trim();
                                    if (nt.length() == 0 && mpath.length() == 0) {
                                        st.setText("A post cannot be empty.");
                                        return;
                                    }
                                    st.setText("Saving...");
                                    async(new Work() {
                                        public void run() throws Exception {
                                            Api.editPost(id, nt);
                                        }
                                    }, new Runnable() {
                                        public void run() {
                                            try {
                                                p.put("body", nt);
                                                p.put("edited_at", "2000-01-01T00:00:00");
                                            } catch (Exception ignore) {
                                            }
                                            homeLoaded = false;
                                            reopen.run();
                                        }
                                    }, null, st);
                                }
                            }).setNegativeButton("Cancel", null).show();
                }
            });
            pin.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    st.setText("Pinning...");
                    async(new Work() {
                        public void run() throws Exception {
                            Api.pinPost(Long.valueOf(id));
                        }
                    }, new Runnable() {
                        public void run() {
                            st.setText("Pinned to the top of your profile.");
                        }
                    }, null, st);
                }
            });
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    new AlertDialog.Builder(MainActivity.this).setTitle("Delete this post?")
                            .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    deleteWithUndo(p);
                                    back.run();
                                }
                            }).setNegativeButton("Cancel", null).show();
                }
            });
        }

        add(h, st);
        add(h, sub("Replies", 14));

        final ArrayList<JSONObject> rPosts = new ArrayList<JSONObject>();
        ListView rl = styledList();
        rl.addHeaderView(h, null, false);
        final PostAdapter rAdapter = new PostAdapter(rPosts);
        rl.setAdapter(rAdapter);

        final EditText reply = field("Write a reply...", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        reply.setFilters(new InputFilter[] { new InputFilter.LengthFilter(500) });
        reply.setMaxLines(3);
        reply.setMinHeight(dp(40));
        final Button send = styled("Reply", true, 13);
        LinearLayout replyRow = rowOf();
        replyRow.addView(reply, new LinearLayout.LayoutParams(0, WRAP, 1f));
        replyRow.addView(send, wrapLp());
        LinearLayout l = column();
        l.addView(rl, fill());
        add(l, replyRow);
        screen(l, -1, back);

        final Runnable loadReplies = new Runnable() {
            public void run() {
                final JSONArray[] box = new JSONArray[1];
                async(new Work() {
                    public void run() throws Exception {
                        box[0] = Api.feed("post_feed", "parent_id=eq." + id
                                + "&order=created_at.asc", 50, 0);
                    }
                }, new Runnable() {
                    public void run() {
                        fillPosts(box[0], true, rPosts);
                        rAdapter.notifyDataSetChanged();
                    }
                }, null, st);
            }
        };

        like.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final boolean want = !liked[0];
                like.setEnabled(false);
                async(new Work() {
                    public void run() throws Exception {
                        if (want) {
                            Api.like(id);
                        } else {
                            Api.unlike(id);
                        }
                    }
                }, new Runnable() {
                    public void run() {
                        liked[0] = want;
                        likes[0] += want ? 1 : -1;
                        try {
                            p.put("liked_by_me", want);
                            p.put("like_count", likes[0]);
                        } catch (Exception ignore) {
                        }
                        relabel.run();
                        like.setEnabled(true);
                    }
                }, new Runnable() {
                    public void run() {
                        like.setEnabled(true);
                    }
                }, st);
            }
        });
        profile.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showProfile(author, reopen);
            }
        });
        copy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setText(str(p, "body"));
                toast("Copied");
            }
        });
        backBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                back.run();
            }
        });
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = reply.getText().toString().trim();
                if (t.length() == 0) {
                    return;
                }
                send.setEnabled(false);
                st.setText("Sending...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.post(t, id, null, null);
                    }
                }, new Runnable() {
                    public void run() {
                        reply.setText("");
                        send.setEnabled(true);
                        st.setText("");
                        homeLoaded = false;
                        loadReplies.run();
                    }
                }, new Runnable() {
                    public void run() {
                        send.setEnabled(true);
                    }
                }, st);
            }
        });
        rl.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long rid) {
                int idx = position - 1;
                if (idx >= 0 && idx < rPosts.size()) {
                    showPost(rPosts.get(idx), reopen);
                }
            }
        });
        loadReplies.run();
        async(new Work() {
            public void run() throws Exception {
                Api.recordView(id);
            }
        }, null, null, null);
    }

    // ==================== profile ====================
    private void showProfile(final String name, final Runnable back) {
        final boolean me = name.equals(Api.username);
        final Runnable reopen = new Runnable() {
            public void run() {
                showProfile(name, back);
            }
        };

        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setPadding(dp(2), dp(2), dp(2), dp(2));

        final ImageView cover = new ImageView(this);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setVisibility(View.GONE);
        h.addView(cover, new LinearLayout.LayoutParams(MATCH, dp(110)));

        LinearLayout top = rowOf();
        final ImageView avatar = new ImageView(this);
        bindAvatar(avatar, "", name, dp(72));
        top.addView(avatar, new LinearLayout.LayoutParams(dp(72), dp(72)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(10), 0, 0, 0);
        final TextView nameView = text("@" + name, 20);
        nameView.setTypeface(null, Typeface.BOLD);
        final TextView atView = sub("@" + name, 14);
        final LinearLayout badgeRow = rowOf();
        final TextView followsYou = sub("", 12);
        followsYou.setTextColor(ACCENT);
        followsYou.setVisibility(View.GONE);
        names.addView(nameView);
        names.addView(atView);
        names.addView(badgeRow);
        names.addView(followsYou);
        top.addView(names, new LinearLayout.LayoutParams(0, WRAP, 1f));
        add(h, top);

        final TextView about = text("Loading...", 14);
        add(h, about);
        final TextView mutualView = sub("", 12);
        add(h, mutualView);
        final Button postsB = small("Posts", false);
        final Button followersB = small("Followers", false);
        final Button followingB = small("Following", false);
        LinearLayout counts = rowOf();
        counts.addView(postsB, weighted());
        counts.addView(followersB, weighted());
        counts.addView(followingB, weighted());
        add(h, counts);

        final Button follow = styled("Follow", true, 13);
        final Button edit = styled("Edit profile", true, 13);
        final Button message = styled("Message", false, 13);
        final Button gallery = styled("Photos", false, 13);
        final Button reportU = styled("Report", false, 13);
        final Button settingsB = styled("Settings", false, 13);
        follow.setVisibility(View.GONE);
        edit.setVisibility(View.GONE);
        settingsB.setVisibility(View.GONE);
        message.setVisibility(View.GONE);
        gallery.setVisibility(View.GONE);
        reportU.setVisibility(View.GONE);
        LinearLayout act1 = rowOf();
        act1.addView(follow, weighted());
        act1.addView(edit, weighted());
        act1.addView(message, weighted());
        add(h, act1);
        LinearLayout act2 = rowOf();
        act2.addView(gallery, weighted());
        act2.addView(reportU, weighted());
        add(h, act2);
        add(h, settingsB);
        final TextView st = statusText();
        add(h, st);
        add(h, sub("Posts", 14));

        final ArrayList<JSONObject> pPosts = new ArrayList<JSONObject>();
        ListView pl = styledList();
        pl.addHeaderView(h, null, false);
        final PostAdapter pAdapter = new PostAdapter(pPosts);
        pAdapter.rowBack = reopen;
        pl.setAdapter(pAdapter);
        LinearLayout l = column();
        l.addView(pl, fill());
        screen(l, me ? 2 : -1, back);

        final JSONObject[] prof = new JSONObject[1];
        final JSONArray[] feed = new JSONArray[1];
        final JSONObject[] pinned = new JSONObject[1];
        final boolean[] following = new boolean[1];
        final boolean[] pending = new boolean[1];
        final boolean[] followsMe = { false };
        final int[] followers = new int[1];
        final String[] mutualText = { "" };

        final Runnable render = new Runnable() {
            public void run() {
                JSONObject o = prof[0];
                String dn = str(o, "display_name");
                nameView.setText(dn.length() > 0 ? dn : "@" + name);
                nameView.setTextColor(accentColor(str(o, "accent")));
                badgeRow.removeAllViews();
                if (o.optBoolean("verified", false)) {
                    badgeRow.addView(tag("verified", 0xFF4EA8FF), wrapLp());
                }
                String s = "";
                String pro = str(o, "pronouns");
                String bio = str(o, "bio");
                String loc = str(o, "location");
                String web = str(o, "website");
                if (pro.length() > 0) {
                    s += pro + "\n";
                }
                if (bio.length() > 0) {
                    s += bio + "\n";
                }
                if (loc.length() > 0) {
                    s += "Location: " + loc + "\n";
                }
                if (web.length() > 0) {
                    s += "Website: " + web + "\n";
                }
                String links = str(o, "links");
                if (links.length() > 0) {
                    s += "Links: " + links + "\n";
                }
                String bday = str(o, "birthday");
                if (bday.length() > 0) {
                    s += "Birthday: " + bday + "\n";
                }
                if (o.optBoolean("is_private", false)) {
                    s += "Private account\n";
                }
                String ls = str(o, "last_seen");
                if (ls.length() > 0) {
                    s += "Active " + timeAgo(ls) + "\n";
                }
                Date joined = parseTime(str(o, "created_at"));
                if (joined != null) {
                    s += "Joined " + new SimpleDateFormat("d MMM yyyy", Locale.US).format(joined);
                }
                about.setText(s.trim().length() == 0 ? "No bio yet." : s.trim());
                mutualView.setText(mutualText[0]);
                postsB.setText("Posts " + o.optInt("posts", 0));
                followersB.setText("Followers " + followers[0]);
                followingB.setText("Following " + o.optInt("following", 0));
                follow.setText(following[0] ? "Unfollow"
                        : (pending[0] ? "Requested" : "Follow"));
                followsYou.setVisibility(followsMe[0] ? View.VISIBLE : View.GONE);
                followsYou.setText(followsMe[0] ? "Follows you" : "");
            }
        };

        async(new Work() {
            public void run() throws Exception {
                prof[0] = Api.profile(name);
                if (prof[0] != null) {
                    boolean priv = prof[0].optBoolean("is_private", false);
                    boolean canSee = me || !priv || prof[0].optBoolean("i_follow", false);
                    if (canSee) {
                        feed[0] = Api.feed("post_feed", "author_id=eq." + prof[0].getString("id")
                                + "&parent_id=is.null&order=created_at.desc", PAGE, 0);
                        long pid = prof[0].optLong("pinned_post_id", 0L);
                        if (!prof[0].isNull("pinned_post_id") && pid > 0) {
                            pinned[0] = Api.getPost(pid);
                        }
                    }
                    if (!me) {
                        try {
                            followsMe[0] = Api.followsMe(prof[0].getString("id"));
                            ArrayList<String> m = Api.mutuals(prof[0].getString("id"));
                            if (m.size() > 0) {
                                String ms = "Followed by ";
                                for (int i = 0; i < m.size() && i < 4; i++) {
                                    ms += (i > 0 ? ", " : "") + "@" + m.get(i);
                                }
                                if (m.size() > 4) {
                                    ms += " and more";
                                }
                                mutualText[0] = ms;
                            }
                        } catch (Exception ignore) {
                        }
                    }
                }
            }
        }, new Runnable() {
            public void run() {
                if (prof[0] == null) {
                    about.setText("No such user.");
                    return;
                }
                following[0] = prof[0].optBoolean("i_follow", false);
                pending[0] = prof[0].optBoolean("follow_pending", false);
                followers[0] = prof[0].optInt("followers", 0);
                render.run();
                if (me) {
                    edit.setVisibility(View.VISIBLE);
                    settingsB.setVisibility(View.VISIBLE);
                } else {
                    follow.setVisibility(View.VISIBLE);
                    message.setVisibility(View.VISIBLE);
                    reportU.setVisibility(View.VISIBLE);
                }
                gallery.setVisibility(View.VISIBLE);
                String ap = str(prof[0], "avatar_path");
                if (ap.length() > 0) {
                    bindAvatar(avatar, ap, name, dp(72));
                }
                String cp = str(prof[0], "cover_path");
                if (cp.length() > 0) {
                    loadImage(cp, cover, 720, st);
                }
                fillPosts(feed[0], true, pPosts);
                if (pinned[0] != null) {
                    long pid = pinned[0].optLong("id");
                    for (int i = pPosts.size() - 1; i >= 0; i--) {
                        if (pPosts.get(i).optLong("id") == pid) {
                            pPosts.remove(i);
                        }
                    }
                    pPosts.add(0, pinned[0]);
                    st.setText("The first post is pinned.");
                }
                pAdapter.notifyDataSetChanged();
            }
        }, null, st);

        follow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] == null) {
                    return;
                }
                final String pid = prof[0].optString("id");
                final boolean want = !following[0] && !pending[0];
                final boolean wasFollowing = following[0];
                follow.setEnabled(false);
                async(new Work() {
                    public void run() throws Exception {
                        if (want) {
                            Api.follow(pid);
                        } else {
                            Api.unfollow(pid);
                        }
                    }
                }, new Runnable() {
                    public void run() {
                        if (want) {
                            if (prof[0].optBoolean("is_private", false)) {
                                pending[0] = true;
                            } else {
                                following[0] = true;
                                followers[0]++;
                            }
                        } else {
                            if (wasFollowing) {
                                followers[0]--;
                            }
                            following[0] = false;
                            pending[0] = false;
                        }
                        render.run();
                        follow.setEnabled(true);
                        homeLoaded = false;
                    }
                }, new Runnable() {
                    public void run() {
                        follow.setEnabled(true);
                    }
                }, st);
            }
        });
        edit.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] != null) {
                    showEditProfile(prof[0], reopen);
                }
            }
        });
        settingsB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showSettings();
            }
        });
        followersB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] == null) {
                    return;
                }
                final String pid = prof[0].optString("id");
                showPeople("Followers", new Loader() {
                    public ArrayList<String> load() throws Exception {
                        return Api.followersOf(pid);
                    }
                }, reopen, st);
            }
        });
        followingB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] == null) {
                    return;
                }
                final String pid = prof[0].optString("id");
                showPeople("Following", new Loader() {
                    public ArrayList<String> load() throws Exception {
                        return Api.followingOf(pid);
                    }
                }, reopen, st);
            }
        });
        message.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] != null) {
                    showChat(prof[0].optString("id"), name, str(prof[0], "avatar_path"));
                }
            }
        });
        gallery.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] != null) {
                    showGallery(prof[0].optString("id"), name, reopen);
                }
            }
        });
        reportU.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] != null) {
                    reportDialog(null, prof[0].optString("id"), st);
                }
            }
        });
        pl.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long rid) {
                int idx = position - 1;
                if (idx >= 0 && idx < pPosts.size()) {
                    showPost(pPosts.get(idx), reopen);
                }
            }
        });
    }

    private void reloadEdit(final Runnable done) {
        final JSONObject[] box = new JSONObject[1];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.profile(Api.username);
            }
        }, new Runnable() {
            public void run() {
                if (box[0] != null) {
                    avatarCache.clear();
                    showEditProfile(box[0], done);
                }
            }
        }, null, status);
    }

    private void showEditProfile(final JSONObject prof, final Runnable done) {
        LinearLayout l = column();
        add(l, title("Edit profile"));

        LinearLayout top = rowOf();
        final ImageView avatar = new ImageView(this);
        bindAvatar(avatar, str(prof, "avatar_path"), Api.username, dp(96));
        top.addView(avatar, new LinearLayout.LayoutParams(dp(96), dp(96)));
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        final Button change = small("Change photo", false);
        final Button remove = small("Remove photo", false);
        final Button changeCover = small("Change cover", false);
        final Button removeCover = small("Remove cover", false);
        side.addView(change, wide());
        side.addView(remove, wide());
        side.addView(changeCover, wide());
        side.addView(removeCover, wide());
        top.addView(side, new LinearLayout.LayoutParams(0, WRAP, 1f));
        add(l, top);
        final TextView st = sub("Changing or removing a picture saves right away. "
                + "Avatars are cropped to a square. The cover is the wide banner on your profile.",
                12);
        add(l, st);
        if (str(prof, "cover_path").length() > 0) {
            final ImageView cv = new ImageView(this);
            cv.setAdjustViewBounds(true);
            cv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cv.setBackgroundColor(CARD);
            cv.setMinimumHeight(dp(90));
            add(l, cv);
            loadImage(str(prof, "cover_path"), cv, 720, st);
        }

        final EditText dn = field("Display name", InputType.TYPE_CLASS_TEXT);
        dn.setText(str(prof, "display_name"));
        dn.setFilters(new InputFilter[] { new InputFilter.LengthFilter(40) });
        add(l, dn);
        addCounter(l, dn, 40);
        final EditText bio = multiline("Bio (up to 200 characters)", 200);
        bio.setText(str(prof, "bio"));
        add(l, bio);
        addCounter(l, bio, 200);
        final EditText loc = field("Location", InputType.TYPE_CLASS_TEXT);
        loc.setText(str(prof, "location"));
        loc.setFilters(new InputFilter[] { new InputFilter.LengthFilter(40) });
        add(l, loc);
        addCounter(l, loc, 40);
        final EditText web = field("Website",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        web.setText(str(prof, "website"));
        web.setFilters(new InputFilter[] { new InputFilter.LengthFilter(100) });
        add(l, web);
        addCounter(l, web, 100);

        final EditText pro = field("Pronouns (example: he/him)", InputType.TYPE_CLASS_TEXT);
        pro.setText(str(prof, "pronouns"));
        pro.setFilters(new InputFilter[] { new InputFilter.LengthFilter(60) });
        add(l, pro);
        addCounter(l, pro, 60);
        final EditText links = field("Links (example: example.com)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        links.setText(str(prof, "links"));
        links.setFilters(new InputFilter[] { new InputFilter.LengthFilter(400) });
        add(l, links);
        addCounter(l, links, 400);
        final EditText bday = field("Birthday (example: 12 May or 12.5)",
                InputType.TYPE_CLASS_TEXT);
        bday.setText(str(prof, "birthday"));
        bday.setFilters(new InputFilter[] { new InputFilter.LengthFilter(40) });
        add(l, bday);
        addCounter(l, bday, 40);
        final CheckBox privBox = checkbox("Private account (new followers need your OK)");
        privBox.setChecked(prof.optBoolean("is_private", false));
        final CheckBox seenBox = checkbox("Show when I was last active");
        seenBox.setChecked(prof.optBoolean("show_last_seen", true));
        add(l, privBox);
        add(l, seenBox);

        final String[] accent = { str(prof, "accent").length() == 0 ? "purple"
                : str(prof, "accent") };
        final TextView colorLabel = sub("Profile color: " + accent[0], 14);
        add(l, colorLabel);
        LinearLayout colors = rowOf();
        for (int i = 0; i < ACCENT_KEYS.length; i++) {
            final int idx = i;
            Button c = new Button(this);
            c.setBackgroundDrawable(pressable(ACCENT_COLORS[i], ACCENT_COLORS[i], 8));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    accent[0] = ACCENT_KEYS[idx];
                    colorLabel.setText("Profile color: " + accent[0]);
                }
            });
            colors.addView(c, weighted());
        }
        add(l, colors);

        final Button save = button("Save");
        Button cancel = button2("Cancel");
        add(l, save);
        add(l, cancel);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(l);
        screen(sv, 2, done);

        change.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = st;
                pickDone = new Runnable() {
                    public void run() {
                        reloadEdit(done);
                    }
                };
                pickPhoto(REQ_AVATAR);
            }
        });
        remove.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                st.setText("Removing...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.setAvatar(null);
                    }
                }, new Runnable() {
                    public void run() {
                        reloadEdit(done);
                    }
                }, null, st);
            }
        });
        changeCover.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = st;
                coverPick = true;
                pickDone = new Runnable() {
                    public void run() {
                        reloadEdit(done);
                    }
                };
                pickPhoto(REQ_AVATAR);
            }
        });
        removeCover.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                st.setText("Removing cover...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.setCover(null);
                    }
                }, new Runnable() {
                    public void run() {
                        reloadEdit(done);
                    }
                }, null, st);
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String d = dn.getText().toString().trim();
                final String b = bio.getText().toString().trim();
                final String lo = loc.getText().toString().trim();
                final String we = web.getText().toString().trim();
                save.setEnabled(false);
                st.setText("Saving...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.updateProfileFull(d, b, lo, we, accent[0],
                                pro.getText().toString().trim(),
                                links.getText().toString().trim(),
                                bday.getText().toString().trim(),
                                privBox.isChecked(), seenBox.isChecked());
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

    // ==================== search and discovery ====================
    private void showSearch() {
        LinearLayout l = column();
        add(l, title("Search"));
        final EditText q = field("Search people or posts",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        Button go = small("Search", true);
        LinearLayout row = rowOf();
        row.addView(q, new LinearLayout.LayoutParams(0, WRAP, 1f));
        row.addView(go, wrapLp());
        add(l, row);

        final int[] mode = { 0 };
        final Button mPeople = small("People", false);
        final Button mPosts = small("Posts", false);
        final Button mTags = small("Tags", false);
        LinearLayout modes = rowOf();
        modes.addView(mPeople, weighted());
        modes.addView(mPosts, weighted());
        modes.addView(mTags, weighted());
        add(l, modes);

        final TextView st = statusText();
        add(l, st);

        final ArrayList<JSONObject> people = new ArrayList<JSONObject>();
        final ArrayList<String> labels = new ArrayList<String>();
        final ArrayAdapter<String> pAdapter = adapterFor(labels);
        final ListView peopleLv = styledList();
        peopleLv.setAdapter(pAdapter);

        final ArrayList<JSONObject> postList = new ArrayList<JSONObject>();
        final PostAdapter postAdapter = new PostAdapter(postList);
        final ListView postLv = styledList();
        postLv.setAdapter(postAdapter);

        final ArrayList<String> tagLabels = new ArrayList<String>();
        final ArrayList<String> tagNames = new ArrayList<String>();
        final ArrayAdapter<String> tAdapter = adapterFor(tagLabels);
        final ListView tagLv = styledList();
        tagLv.setAdapter(tAdapter);

        l.addView(peopleLv, fill());
        l.addView(postLv, fill());
        l.addView(tagLv, fill());
        screen(l, 1, toHome);

        final Runnable back = new Runnable() {
            public void run() {
                showSearch();
            }
        };
        final Runnable setMode = new Runnable() {
            public void run() {
                peopleLv.setVisibility(mode[0] == 0 ? View.VISIBLE : View.GONE);
                postLv.setVisibility(mode[0] == 1 ? View.VISIBLE : View.GONE);
                tagLv.setVisibility(mode[0] == 2 ? View.VISIBLE : View.GONE);
                mPeople.setTextColor(mode[0] == 0 ? ACCENT : LAV);
                mPosts.setTextColor(mode[0] == 1 ? ACCENT : LAV);
                mTags.setTextColor(mode[0] == 2 ? ACCENT : LAV);
            }
        };
        setMode.run();

        final Runnable runSearch = new Runnable() {
            public void run() {
                final String raw = q.getText().toString().trim();
                final String c = Api.clean(raw);
                if (mode[0] == 2 && raw.length() > 0) {
                    if (c.length() == 0) {
                        st.setText("Hashtags use letters and numbers.");
                        return;
                    }
                    showHashtag(c, back);
                    return;
                }
                if (mode[0] == 2) {
                    st.setText("Finding trending hashtags...");
                    final JSONArray[] box = new JSONArray[1];
                    async(new Work() {
                        public void run() throws Exception {
                            box[0] = Api.recentPosts(200);
                        }
                    }, new Runnable() {
                        public void run() {
                            tagLabels.clear();
                            tagNames.clear();
                            final HashMap<String, Integer> counts = new HashMap<String, Integer>();
                            try {
                                for (int i = 0; box[0] != null && i < box[0].length(); i++) {
                                    String body = box[0].getJSONObject(i).optString("body", "");
                                    java.util.regex.Matcher m = java.util.regex.Pattern
                                            .compile("#([A-Za-z0-9_]{2,30})")
                                            .matcher(body.toLowerCase(Locale.US));
                                    while (m.find()) {
                                        String t = m.group(1);
                                        Integer n = counts.get(t);
                                        counts.put(t, n == null ? 1 : n + 1);
                                    }
                                }
                            } catch (Exception ignore) {
                            }
                            ArrayList<String> all = new ArrayList<String>(counts.keySet());
                            java.util.Collections.sort(all, new java.util.Comparator<String>() {
                                public int compare(String a, String b) {
                                    return counts.get(b).intValue() - counts.get(a).intValue();
                                }
                            });
                            for (int i = 0; i < all.size() && i < 20; i++) {
                                String t = all.get(i);
                                tagNames.add(t);
                                tagLabels.add("#" + t + "   (" + counts.get(t)
                                        + " in recent posts)");
                            }
                            tAdapter.notifyDataSetChanged();
                            st.setText(tagNames.size() == 0
                                    ? "No hashtags yet. Type one above and tap Search."
                                    : "Trending hashtags. Tap one to open it:");
                        }
                    }, null, st);
                    return;
                }
                if (mode[0] == 1) {
                    if (c.length() == 0) {
                        st.setText("Type a word to search posts.");
                        return;
                    }
                    st.setText("Searching posts...");
                    final JSONArray[] box = new JSONArray[1];
                    async(new Work() {
                        public void run() throws Exception {
                            box[0] = Api.searchPosts(raw);
                        }
                    }, new Runnable() {
                        public void run() {
                            fillPosts(box[0], true, postList);
                            postAdapter.notifyDataSetChanged();
                            st.setText(postList.size() == 0 ? "No posts found."
                                    : postList.size() + " posts found:");
                        }
                    }, null, st);
                    return;
                }
                if (raw.length() > 0 && c.length() == 0) {
                    st.setText("Use letters and numbers to search.");
                    return;
                }
                st.setText(raw.length() == 0 ? "Loading people you might like..." : "Searching...");
                final JSONArray[] box = new JSONArray[1];
                async(new Work() {
                    public void run() throws Exception {
                        box[0] = raw.length() == 0 ? Api.suggestions() : Api.search(raw);
                    }
                }, new Runnable() {
                    public void run() {
                        fillPeople(box[0], people, labels);
                        pAdapter.notifyDataSetChanged();
                        if (people.size() == 0) {
                            st.setText(raw.length() == 0 ? "No suggestions right now."
                                    : "Nobody found.");
                        } else {
                            st.setText(raw.length() == 0 ? "People you might like:"
                                    : people.size() + " found:");
                        }
                    }
                }, null, st);
            }
        };

        mPeople.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                mode[0] = 0;
                setMode.run();
                runSearch.run();
            }
        });
        mPosts.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                mode[0] = 1;
                setMode.run();
                runSearch.run();
            }
        });
        mTags.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                mode[0] = 2;
                setMode.run();
                runSearch.run();
            }
        });
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                runSearch.run();
            }
        });
        peopleLv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < people.size()) {
                    showProfile(str(people.get(position), "username"), back);
                }
            }
        });
        postLv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < postList.size()) {
                    showPost(postList.get(position), back);
                }
            }
        });
        tagLv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < tagNames.size()) {
                    showHashtag(tagNames.get(position), back);
                }
            }
        });
        runSearch.run();
    }

    // ==================== settings ====================
    private void form(String title, String[] hints, int[] types, String[] initial,
            String okLabel, final Submit s) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(10), dp(10), dp(10));
        final EditText[] fs = new EditText[hints.length];
        for (int i = 0; i < hints.length; i++) {
            fs[i] = field(hints[i], types[i]);
            if (initial != null && initial[i] != null) {
                fs[i].setText(initial[i]);
            }
            box.addView(fs[i], wide());
        }
        new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setPositiveButton(okLabel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String[] v = new String[fs.length];
                        for (int i = 0; i < fs.length; i++) {
                            v[i] = fs[i].getText().toString();
                        }
                        s.go(v);
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void showSettings() {
        LinearLayout l = column();
        add(l, title("Settings"));
        add(l, sub("Signed in as @" + Api.username + "   (Chirp " + Api.VERSION_NAME + ")", 14));

        add(l, text("Look", 16));
        final Button theme = styled("Theme: " + THEMES[Api.prefs.getInt("theme", 0)], false, 14);
        final Button size = styled("Text size: " + SIZES[Api.prefs.getInt("textsize", 2)],
                false, 14);
        final Button accentB = styled("App color: "
                + accentName(Api.prefs.getInt("themeaccent", -1)), false, 14);
        add(l, theme);
        add(l, size);
        add(l, accentB);
        add(l, sub("App color changes the buttons and highlights everywhere. "
                + "\"Theme default\" uses the color of the theme above.", 12));

        add(l, text("Photos and data", 16));
        final int qidx = Api.prefs.getInt("photoq", 1);
        final Button quality = styled("Photo quality: "
                + QUALITY_SHORT[qidx < 0 || qidx >= QUALITY_SHORT.length ? 1 : qidx],
                false, 14);
        final Button low = styled("Low data mode: " + (lowData() ? "ON" : "OFF"), false, 14);
        add(l, quality);
        add(l, sub("Higher quality uploads take longer. A small preview is always made for "
                + "the timeline.", 12));
        add(l, low);
        add(l, sub("Low data mode loads photos only when you tap them.", 12));

        add(l, text("Account", 16));
        Button rename = styled("Change username", false, 14);
        Button pw = styled("Change password", false, 14);
        Button mail = styled("Contact email", false, 14);
        Button del = styled("Delete my account", false, 14);
        add(l, rename);
        add(l, pw);
        add(l, mail);
        add(l, sub("Your contact email is private. It cannot recover a lost password yet.", 12));
        add(l, del);

        add(l, text("About", 16));
        Button rules = styled("Rules", false, 14);
        Button upd = styled("Check for updates", false, 14);
        Button out = styled("Log out", true, 15);
        add(l, rules);
        add(l, upd);
        add(l, out);
        final TextView st = statusText();
        add(l, st);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(l);
        screen(sv, 3, toHome);

        theme.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int n = (Api.prefs.getInt("theme", 0) + 1) % THEMES.length;
                Api.prefs.edit().putInt("theme", n).commit();
                applyTheme(n);
                showSettings();
            }
        });
        size.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int n = (Api.prefs.getInt("textsize", 2) + 1) % SIZES.length;
                Api.prefs.edit().putInt("textsize", n).commit();
                size.setText("Text size: " + SIZES[n]);
            }
        });
        accentB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int cur = Api.prefs.getInt("themeaccent", -1);
                int n = cur + 1;
                if (n >= ACCENT_KEYS.length) {
                    n = -1;
                }
                Api.prefs.edit().putInt("themeaccent", n).commit();
                applyTheme(Api.prefs.getInt("theme", 0));
                showSettings();
            }
        });
        quality.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int n = (Api.prefs.getInt("photoq", 1) + 1) % QUALITY.length;
                Api.prefs.edit().putInt("photoq", n).commit();
                quality.setText("Photo quality: " + QUALITY[n]);
            }
        });
        low.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean on = !lowData();
                Api.prefs.edit().putBoolean("lowdata", on).commit();
                low.setText("Low data mode: " + (on ? "ON" : "OFF"));
            }
        });

        rules.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Chirp rules")
                        .setMessage(RULES).setPositiveButton("OK", null).show();
            }
        });
        upd.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                st.setText("Checking...");
                final String[][] box = new String[1][];
                async(new Work() {
                    public void run() throws Exception {
                        box[0] = Api.latestVersion();
                    }
                }, new Runnable() {
                    public void run() {
                        int latest = 0;
                        try {
                            latest = Integer.parseInt(box[0][0]);
                        } catch (Exception ignore) {
                        }
                        if (latest > Api.VERSION_CODE) {
                            st.setText("New version " + box[0][1] + " is available. " + box[0][2]
                                    + " Get it from the Chirp releases page.");
                        } else {
                            st.setText("You have the newest version (" + Api.VERSION_NAME + ").");
                        }
                    }
                }, null, st);
            }
        });

        rename.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                form("Change username", new String[] { "New username" },
                        new int[] { InputType.TYPE_CLASS_TEXT
                                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS },
                        new String[] { Api.username }, "Save", new Submit() {
                            public void go(String[] v) {
                                final String n = v[0].trim().toLowerCase();
                                if (!n.matches("[a-z0-9_]{3,20}")) {
                                    st.setText("Username: 3 to 20 letters, numbers or underscores.");
                                    return;
                                }
                                st.setText("Saving...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.renameUser(n);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        toast("Username changed.");
                                        showSettings();
                                    }
                                }, null, st);
                            }
                        });
            }
        });

        pw.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int pt = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
                form("Change password",
                        new String[] { "Current password", "New password", "Repeat new password" },
                        new int[] { pt, pt, pt }, null, "Change", new Submit() {
                            public void go(final String[] v) {
                                if (v[1].length() < 6) {
                                    st.setText("The new password must be at least 6 characters.");
                                    return;
                                }
                                if (!v[1].equals(v[2])) {
                                    st.setText("The two new passwords are not the same.");
                                    return;
                                }
                                st.setText("Changing password...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.changePassword(v[0], v[1]);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        st.setText("");
                                        toast("Password changed.");
                                    }
                                }, null, st);
                            }
                        });
            }
        });

        mail.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                st.setText("Loading...");
                final String[] cur = new String[1];
                async(new Work() {
                    public void run() throws Exception {
                        cur[0] = Api.contactEmail();
                    }
                }, new Runnable() {
                    public void run() {
                        st.setText("");
                        form("Contact email (private)", new String[] { "Email (leave empty to remove)" },
                                new int[] { InputType.TYPE_CLASS_TEXT
                                        | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS },
                                new String[] { cur[0] }, "Save", new Submit() {
                                    public void go(String[] v) {
                                        final String e = v[0].trim();
                                        if (e.length() > 0 && e.indexOf('@') < 0) {
                                            st.setText("That email does not look right.");
                                            return;
                                        }
                                        st.setText("Saving...");
                                        async(new Work() {
                                            public void run() throws Exception {
                                                Api.setContactEmail(e);
                                            }
                                        }, new Runnable() {
                                            public void run() {
                                                st.setText("");
                                                toast("Saved.");
                                            }
                                        }, null, st);
                                    }
                                });
                    }
                }, null, st);
            }
        });

        del.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                form("Delete account forever", new String[] { "Type your password to confirm" },
                        new int[] { InputType.TYPE_CLASS_TEXT
                                | InputType.TYPE_TEXT_VARIATION_PASSWORD },
                        null, "Delete forever", new Submit() {
                            public void go(final String[] v) {
                                st.setText("Deleting your account...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.deleteAccount(v[0]);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        homeLoaded = false;
                                        posts.clear();
                                        toast("Your account was deleted.");
                                        showLogin();
                                    }
                                }, null, st);
                            }
                        });
            }
        });

        out.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Api.logout();
                homeLoaded = false;
                posts.clear();
                pendingData = null;
                pendingThumb = null;
                avatarCache.clear();
                Api.prefs.edit().putString("draft_cur", "").commit();
                showLogin();
            }
        });
    }

    // ==================== 0.9 helpers ====================
    private Runnable recChatDone;

    private void refreshUnread() {
        async(new Work() {
            public void run() throws Exception {
                final int[] c = Api.unreadCounts();
                runOnUiThread(new Runnable() {
                    public void run() {
                        unread = c;
                        if (notifChip != null) {
                            notifChip.setText("Notifications"
                                    + (unread[1] > 0 ? " (" + unread[1] + ")" : ""));
                        }
                        if (msgChip != null) {
                            msgChip.setText("Messages"
                                    + (unread[0] > 0 ? " (" + unread[0] + ")" : ""));
                        }
                    }
                });
            }
        }, null, null, null);
    }

    private void checkAdmin() {
        async(new Work() {
            public void run() throws Exception {
                Api.touchLastSeen();
                final boolean a = Api.isAdmin();
                boolean priv = false;
                try {
                    JSONObject me = Api.profile(Api.username);
                    priv = me != null && me.optBoolean("is_private", false);
                } catch (Exception ignore) {
                }
                final boolean pv = priv;
                runOnUiThread(new Runnable() {
                    public void run() {
                        adminFlag = a;
                        if (adminChip != null) {
                            adminChip.setVisibility(adminFlag ? View.VISIBLE : View.GONE);
                        }
                        if (reqChip != null) {
                            reqChip.setVisibility(pv ? View.VISIBLE : View.GONE);
                        }
                    }
                });
            }
        }, null, null, null);
    }

    private String accentName(int i) {
        if (i < 0 || i >= ACCENT_KEYS.length) {
            return "Theme default";
        }
        String k = ACCENT_KEYS[i];
        return Character.toUpperCase(k.charAt(0)) + k.substring(1);
    }

    // ---------- audio (voice notes) ----------
    private void stopAudio() {
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignore) {
            }
            try {
                player.release();
            } catch (Exception ignore) {
            }
            player = null;
        }
        if (recorder != null) {
            try {
                recorder.stop();
            } catch (Exception ignore) {
            }
            try {
                recorder.release();
            } catch (Exception ignore) {
            }
            recorder = null;
        }
        if (recTick != null) {
            handler.removeCallbacks(recTick);
            recTick = null;
        }
    }

    private void playAudio(final String path, final TextView err) {
        stopAudio();
        err.setText("Loading voice note...");
        async(new Work() {
            public void run() throws Exception {
                byte[] d = Api.download(path);
                if (d == null || d.length < 8) {
                    throw new Exception("The voice note file is empty.");
                }
                audioFile = new File(getCacheDir(), "chirp_voice.amr");
                FileOutputStream fo = new FileOutputStream(audioFile);
                try {
                    fo.write(d);
                } finally {
                    fo.close();
                }
            }
        }, new Runnable() {
            public void run() {
                if (startVoicePlayer(audioFile)) {
                    err.setText("Playing voice note...");
                    if (player != null) {
                        player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                            public void onCompletion(MediaPlayer mp) {
                                err.setText("");
                                stopAudio();
                            }
                        });
                    }
                } else {
                    try {
                        Intent i = new Intent(Intent.ACTION_VIEW);
                        i.setDataAndType(Uri.fromFile(audioFile), "audio/*");
                        startActivity(i);
                        err.setText("Opening the voice note in your music player...");
                    } catch (Exception e) {
                        err.setText("This phone has no player for AMR voice notes.");
                    }
                }
            }
        }, null, err);
    }

    // Tries three ways to play an AMR file; old phones are picky about MediaPlayer.
    private boolean startVoicePlayer(File f) {
        FileInputStream fis = null;
        MediaPlayer mp = null;
        try {
            fis = new FileInputStream(f);
            mp = new MediaPlayer();
            mp.setAudioStreamType(android.media.AudioManager.STREAM_MUSIC);
            mp.setDataSource(fis.getFD());
            mp.prepare();
            mp.start();
            player = mp;
            return true;
        } catch (Throwable e) {
            if (mp != null) {
                try {
                    mp.release();
                } catch (Throwable ignore) {
                }
            }
        } finally {
            if (fis != null) {
                try {
                    fis.close();
                } catch (Throwable ignore) {
                }
            }
        }
        try {
            mp = new MediaPlayer();
            mp.setAudioStreamType(android.media.AudioManager.STREAM_MUSIC);
            mp.setDataSource(f.getAbsolutePath());
            mp.prepare();
            mp.start();
            player = mp;
            return true;
        } catch (Throwable e) {
            if (mp != null) {
                try {
                    mp.release();
                } catch (Throwable ignore) {
                }
            }
        }
        try {
            mp = MediaPlayer.create(this, Uri.fromFile(f));
            if (mp != null) {
                mp.setAudioStreamType(android.media.AudioManager.STREAM_MUSIC);
                mp.start();
                player = mp;
                return true;
            }
        } catch (Throwable ignore) {
        }
        return false;
    }

    private void toggleRecord(final Button btn, final TextView st) {
        if (recorder != null) {
            final boolean forChat = recChat;
            final String peer = recChatPeer;
            final Runnable done = recChatDone;
            recChatPeer = null;
            recChatDone = null;
            boolean failed = false;
            try {
                recorder.stop();
            } catch (Exception e) {
                failed = true;
            }
            try {
                recorder.release();
            } catch (Exception ignore) {
            }
            recorder = null;
            if (recTick != null) {
                handler.removeCallbacks(recTick);
                recTick = null;
            }
            btn.setText("Audio");
            if (failed) {
                st.setText("Recording was too short. Try again.");
                return;
            }
            final File f = recFile;
            if (forChat && peer != null && done != null) {
                sendVoiceMessage(peer, f, st, done);
                return;
            }
            st.setText("Preparing voice note...");
            async(new Work() {
                public void run() throws Exception {
                    byte[] b = readBytes(fileOpener(f), MAX_BYTES);
                    if (b.length == 0) {
                        throw new Exception("Nothing was recorded.");
                    }
                    pendingData = b;
                    pendingThumb = null;
                    pendingType = "audio";
                    pendingExt = "amr";
                    pendingMime = "audio/amr";
                }
            }, new Runnable() {
                public void run() {
                    st.setText("");
                    showAttachment();
                }
            }, null, st);
            return;
        }
        try {
            recFile = new File(getCacheDir(), "chirp_rec.amr");
            recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.AMR_NB);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB);
            recorder.setAudioChannels(1);
            recorder.setAudioSamplingRate(8000);
            recorder.setAudioEncodingBitRate(12200);
            recorder.setMaxDuration(30000);
            recorder.setOutputFile(recFile.getAbsolutePath());
            recorder.prepare();
            recorder.start();
        } catch (Exception e) {
            recorder = null;
            st.setText("Could not start the recorder. Check the microphone permission.");
            return;
        }
        btn.setText("Stop");
        recStatus = st;
        final long start = System.currentTimeMillis();
        recTick = new Runnable() {
            public void run() {
                if (recorder == null) {
                    return;
                }
                long s = (System.currentTimeMillis() - start) / 1000L;
                st.setText("Recording... " + s + "s. Tap Stop. (Max 30s)");
                if (s >= 30L) {
                    toggleRecord(btn, st);
                    return;
                }
                handler.postDelayed(this, 1000L);
            }
        };
        handler.post(recTick);
    }

    private void sendVoiceMessage(final String peerId, final File f, final TextView st,
            final Runnable done) {
        st.setText("Sending voice note...");
        async(new Work() {
            public void run() throws Exception {
                byte[] b = readBytes(fileOpener(f), MAX_BYTES);
                if (b.length == 0) {
                    throw new Exception("Nothing was recorded.");
                }
                String mp = Api.uploadAudio(b);
                Api.sendMessage(peerId, "[audio] " + mp);
            }
        }, new Runnable() {
            public void run() {
                st.setText("");
                done.run();
            }
        }, null, st);
    }

    // ---------- polls, reports, hashtags, gallery ----------
    private void loadPoll(final long postId, final LinearLayout box, final TextView err,
            final Runnable reopen) {
        err.setText("Loading poll...");
        final JSONArray[] res = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                res[0] = Api.pollOptions(postId);
            }
        }, new Runnable() {
            public void run() {
                err.setText("");
                final JSONArray a = res[0];
                box.removeAllViews();
                if (a == null || a.length() == 0) {
                    return;
                }
                boolean mine = false;
                int total = 0;
                for (int i = 0; i < a.length(); i++) {
                    try {
                        JSONObject o = a.getJSONObject(i);
                        if (o.optBoolean("mine", false)) {
                            mine = true;
                        }
                        total += o.optInt("votes", 0);
                    } catch (Exception ignore) {
                    }
                }
                for (int i = 0; i < a.length(); i++) {
                    try {
                        final JSONObject o = a.getJSONObject(i);
                        final long oid = o.optLong("id");
                        int v = o.optInt("votes", 0);
                        int pct = total > 0 ? Math.round(v * 100f / total) : 0;
                        final boolean voted = mine || o.optBoolean("mine", false);
                        Button b = styled(o.optString("text")
                                + (voted ? "  -  " + v + " votes (" + pct + "%)" : ""),
                                false, 13);
                        b.setEnabled(!voted);
                        b.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.votePoll(postId, oid);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        loadPoll(postId, box, err, reopen);
                                    }
                                }, null, err);
                            }
                        });
                        box.addView(b, wide());
                    } catch (Exception ignore) {
                    }
                }
            }
        }, null, err);
    }

    private void reportDialog(final Long postId, final String userId, final TextView st) {
        final String[] reasons = { "Spam or scam", "Bullying or harassment", "Hate speech",
                "Fake account or impersonation", "Private information shared", "Something else" };
        new AlertDialog.Builder(this).setTitle("Why are you reporting this?")
                .setItems(reasons, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        st.setText("Sending report...");
                        async(new Work() {
                            public void run() throws Exception {
                                Api.report(reasons[which], postId, userId);
                            }
                        }, new Runnable() {
                            public void run() {
                                st.setText("Report sent. Thank you. The owner will check it.");
                            }
                        }, null, st);
                    }
                }).show();
    }

    private void showHashtag(final String tag, final Runnable back) {
        LinearLayout l = column();
        add(l, title("#" + Api.clean(tag)));
        final TextView st = statusText();
        add(l, st);
        final ArrayList<JSONObject> list = new ArrayList<JSONObject>();
        ListView lv = styledList();
        final PostAdapter pa = new PostAdapter(list);
        lv.setAdapter(pa);
        l.addView(lv, fill());
        screen(l, -1, back);
        final Runnable reopen = new Runnable() {
            public void run() {
                showHashtag(tag, back);
            }
        };
        st.setText("Loading...");
        final JSONArray[] box = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.hashtagPosts(tag);
            }
        }, new Runnable() {
            public void run() {
                fillPosts(box[0], true, list);
                pa.notifyDataSetChanged();
                st.setText(list.size() == 0 ? "No posts with this hashtag yet." : "");
            }
        }, null, st);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < list.size()) {
                    showPost(list.get(position), reopen);
                }
            }
        });
    }

    private void showGallery(final String profileId, final String username, final Runnable back) {
        LinearLayout l = column();
        add(l, title("@" + username + " media"));
        final TextView st = statusText();
        add(l, st);
        final LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.addView(grid);
        l.addView(sv, fill());
        screen(l, -1, back);
        st.setText("Loading...");
        final JSONArray[] res = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                res[0] = Api.mediaOf(profileId, 60);
            }
        }, new Runnable() {
            public void run() {
                int count = res[0] == null ? 0 : res[0].length();
                st.setText(count == 0 ? "No photos or videos yet."
                        : "Tap a photo to open it full size.");
                LinearLayout r = null;
                for (int i = 0; i < count; i++) {
                    if (i % 3 == 0) {
                        r = rowOf();
                        grid.addView(r, new LinearLayout.LayoutParams(MATCH, WRAP));
                    }
                    try {
                        final JSONObject o = res[0].getJSONObject(i);
                        final String mt = str(o, "media_type");
                        final String mp = str(o, "media_path");
                        if (mt.equals("photo")) {
                            ImageView iv = new ImageView(MainActivity.this);
                            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            iv.setBackgroundDrawable(box(CARD2, 8));
                            r.addView(iv, new LinearLayout.LayoutParams(0, dp(100), 1f));
                            loadPreview(mp, iv, st);
                            iv.setOnClickListener(new View.OnClickListener() {
                                public void onClick(View v) {
                                    showViewer(mp, back);
                                }
                            });
                        } else {
                            Button b = styled("Play video", false, 11);
                            r.addView(b, new LinearLayout.LayoutParams(0, dp(100), 1f));
                            b.setOnClickListener(new View.OnClickListener() {
                                public void onClick(View v) {
                                    playVideo(mp, st);
                                }
                            });
                        }
                    } catch (Exception ignore) {
                    }
                }
            }
        }, null, st);
    }

    // ---------- lists (0.9) ----------
    private void showLists() {
        LinearLayout l = column();
        add(l, title("Lists"));
        add(l, sub("Lists are private groups of people. Their new posts show in one feed.", 12));
        Button newB = button("New list");
        add(l, newB);
        final TextView st = statusText();
        add(l, st);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        l.addView(sv, fill());
        screen(l, -1, toHome);
        st.setText("Loading...");
        final JSONArray[] res = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                res[0] = Api.myLists();
            }
        }, new Runnable() {
            public void run() {
                box.removeAllViews();
                if (res[0] == null || res[0].length() == 0) {
                    st.setText("No lists yet. Tap New list to make one.");
                    return;
                }
                st.setText("");
                for (int i = 0; i < res[0].length(); i++) {
                    try {
                        final JSONObject o = res[0].getJSONObject(i);
                        final long id = o.getLong("id");
                        LinearLayout card = rowOf();
                        card.setBackgroundDrawable(box(CARD, 10));
                        card.setPadding(dp(10), dp(8), dp(10), dp(8));
                        TextView nm = text(o.optString("name"), 15);
                        nm.setTypeface(null, Typeface.BOLD);
                        card.addView(nm, new LinearLayout.LayoutParams(0, WRAP, 1f));
                        Button open = small("Open", true);
                        Button del = small("Delete", false);
                        card.addView(open, wrapLp());
                        card.addView(del, wrapLp());
                        box.addView(card, wide());
                        open.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                showList(id, o.optString("name"));
                            }
                        });
                        del.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                st.setText("Deleting...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.deleteList(id);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        showLists();
                                    }
                                }, null, st);
                            }
                        });
                    } catch (Exception ignore) {
                    }
                }
            }
        }, null, st);
        newB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                form("New list", new String[] { "List name" },
                        new int[] { InputType.TYPE_CLASS_TEXT }, null, "Create", new Submit() {
                            public void go(final String[] v) {
                                final String n = v[0].trim();
                                if (n.length() == 0) {
                                    st.setText("Type a name for the list.");
                                    return;
                                }
                                st.setText("Creating...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.createList(n);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        showLists();
                                    }
                                }, null, st);
                            }
                        });
            }
        });
    }

    private void showList(final long listId, final String name) {
        LinearLayout l = column();
        add(l, title(name));
        final TextView st = statusText();
        add(l, st);
        final ArrayList<JSONObject> list = new ArrayList<JSONObject>();
        ListView lv = styledList();
        final PostAdapter pa = new PostAdapter(list);
        lv.setAdapter(pa);
        l.addView(lv, fill());
        screen(l, -1, toHome);
        final Runnable reopen = new Runnable() {
            public void run() {
                showList(listId, name);
            }
        };
        st.setText("Loading...");
        final JSONArray[] res = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                res[0] = Api.postsByIds(Api.listMemberIds(listId), 40, 0);
            }
        }, new Runnable() {
            public void run() {
                fillPosts(res[0], true, list);
                pa.notifyDataSetChanged();
                st.setText(list.size() == 0
                        ? "No posts yet. Add people to this list from their profiles." : "");
            }
        }, null, st);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < list.size()) {
                    showPost(list.get(position), reopen);
                }
            }
        });
    }

    private void addToListDialog(final String userId, final TextView st, final Runnable done) {
        st.setText("Loading your lists...");
        final JSONArray[] res = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                res[0] = Api.myLists();
            }
        }, new Runnable() {
            public void run() {
                st.setText("");
                final JSONArray ls = res[0];
                final ArrayList<String> names = new ArrayList<String>();
                try {
                    for (int i = 0; ls != null && i < ls.length(); i++) {
                        names.add(ls.getJSONObject(i).getString("name"));
                    }
                } catch (Exception ignore) {
                }
                names.add("+ Create a new list");
                new AlertDialog.Builder(MainActivity.this).setTitle("Add to list")
                        .setItems(names.toArray(new String[names.size()]),
                                new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                if (ls != null && w < ls.length()) {
                                    final long lid = ls.optJSONObject(w).optLong("id");
                                    st.setText("Adding...");
                                    async(new Work() {
                                        public void run() throws Exception {
                                            Api.addToList(lid, userId);
                                        }
                                    }, new Runnable() {
                                        public void run() {
                                            st.setText("Added to the list.");
                                            toast("Added to the list.");
                                        }
                                    }, null, st);
                                } else {
                                    form("New list", new String[] { "List name" },
                                            new int[] { InputType.TYPE_CLASS_TEXT }, null,
                                            "Create", new Submit() {
                                                public void go(final String[] v) {
                                                    final String n = v[0].trim();
                                                    if (n.length() == 0) {
                                                        return;
                                                    }
                                                    st.setText("Creating...");
                                                    async(new Work() {
                                                        public void run() throws Exception {
                                                            long id = Api.createList(n);
                                                            Api.addToList(id, userId);
                                                        }
                                                    }, new Runnable() {
                                                        public void run() {
                                                            st.setText("Added to the new list.");
                                                        }
                                                    }, null, st);
                                                }
                                            });
                                }
                            }
                        }).show();
            }
        }, null, st);
    }

    // ---------- communities (0.9) ----------
    private void showCommunities() {
        LinearLayout l = column();
        add(l, title("Communities"));
        add(l, sub("Small public groups. Members can post inside a community.", 12));
        Button newB = button("New community");
        add(l, newB);
        final TextView st = statusText();
        add(l, st);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        l.addView(sv, fill());
        screen(l, -1, toHome);
        st.setText("Loading...");
        final JSONArray[] res = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                res[0] = Api.communities();
            }
        }, new Runnable() {
            public void run() {
                box.removeAllViews();
                if (res[0] == null || res[0].length() == 0) {
                    st.setText("No communities yet. Tap New community to make the first one.");
                    return;
                }
                st.setText("");
                for (int i = 0; i < res[0].length(); i++) {
                    try {
                        final JSONObject o = res[0].getJSONObject(i);
                        final long id = o.getLong("id");
                        LinearLayout card = new LinearLayout(MainActivity.this);
                        card.setOrientation(LinearLayout.VERTICAL);
                        card.setBackgroundDrawable(box(CARD, 10));
                        card.setPadding(dp(10), dp(8), dp(10), dp(8));
                        TextView nm = text(o.optString("name") + "   ("
                                + o.optInt("member_count", 0) + " members)", 15);
                        nm.setTypeface(null, Typeface.BOLD);
                        card.addView(nm);
                        String d = o.optString("description", "");
                        if (d.length() > 0) {
                            card.addView(sub(d, 12));
                        }
                        Button open = small("Open", true);
                        card.addView(open, wrapLp());
                        box.addView(card, wide());
                        open.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                showCommunity(id, o.optString("name"));
                            }
                        });
                    } catch (Exception ignore) {
                    }
                }
            }
        }, null, st);
        newB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                form("New community",
                        new String[] { "Name (3 to 40 letters)", "Description (optional)" },
                        new int[] { InputType.TYPE_CLASS_TEXT
                                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                                InputType.TYPE_CLASS_TEXT },
                        null, "Create", new Submit() {
                            public void go(final String[] v) {
                                final String n = v[0].trim();
                                if (n.length() < 3) {
                                    st.setText("Type a longer name.");
                                    return;
                                }
                                st.setText("Creating...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.createCommunity(n, v[1].trim());
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        showCommunities();
                                    }
                                }, null, st);
                            }
                        });
            }
        });
    }

    private void showCommunity(final long cid, final String name) {
        final Runnable reopen = new Runnable() {
            public void run() {
                showCommunity(cid, name);
            }
        };
        LinearLayout l = column();
        add(l, title(name));
        final TextView st = statusText();
        add(l, st);
        final Button joinB = small("Join", true);
        final Button leaveB = small("Leave", false);
        Button memB = small("Members", false);
        Button postB = small("+ Post", true);
        final Button delB = small("Delete community", false);
        LinearLayout row = rowOf();
        row.addView(joinB, weighted());
        row.addView(leaveB, weighted());
        row.addView(memB, weighted());
        row.addView(postB, weighted());
        add(l, row);
        add(l, delB);
        final ArrayList<JSONObject> list = new ArrayList<JSONObject>();
        ListView lv = styledList();
        final PostAdapter pa = new PostAdapter(list);
        lv.setAdapter(pa);
        l.addView(lv, fill());
        screen(l, -1, toHome);

        final JSONObject[] info = new JSONObject[1];
        final boolean[] member = { false };
        final boolean[] owner = { false };
        final JSONArray[] feed = new JSONArray[1];
        st.setText("Loading...");
        async(new Work() {
            public void run() throws Exception {
                JSONArray comm = Api.communities();
                for (int i = 0; i < comm.length(); i++) {
                    JSONObject c = comm.getJSONObject(i);
                    if (c.optLong("id") == cid) {
                        info[0] = c;
                        break;
                    }
                }
                ArrayList<Long> mine = Api.myCommunityIds();
                for (int i = 0; i < mine.size(); i++) {
                    if (mine.get(i).longValue() == cid) {
                        member[0] = true;
                        break;
                    }
                }
                feed[0] = Api.communityFeed(cid);
                if (info[0] != null) {
                    owner[0] = info[0].optString("created_by").equals(Api.userId);
                }
            }
        }, new Runnable() {
            public void run() {
                if (info[0] != null) {
                    String d = str(info[0], "description");
                    st.setText((d.length() > 0 ? d + "\n" : "")
                            + info[0].optInt("member_count", 0) + " members");
                }
                joinB.setVisibility(member[0] ? View.GONE : View.VISIBLE);
                leaveB.setVisibility(member[0] ? View.VISIBLE : View.GONE);
                delB.setVisibility(owner[0] ? View.VISIBLE : View.GONE);
                fillPosts(feed[0], true, list);
                pa.notifyDataSetChanged();
            }
        }, null, st);
        joinB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                st.setText("Joining...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.joinCommunity(cid);
                    }
                }, new Runnable() {
                    public void run() {
                        reopen.run();
                    }
                }, null, st);
            }
        });
        leaveB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                st.setText("Leaving...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.leaveCommunity(cid);
                    }
                }, new Runnable() {
                    public void run() {
                        reopen.run();
                    }
                }, null, st);
            }
        });
        delB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Delete this community?")
                        .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.deleteCommunity(cid);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        showCommunities();
                                    }
                                }, null, st);
                            }
                        }).setNegativeButton("Cancel", null).show();
            }
        });
        postB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showComposeIn(cid, reopen);
            }
        });
        memB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final JSONArray[] m = new JSONArray[1];
                async(new Work() {
                    public void run() throws Exception {
                        m[0] = Api.communityMembers(cid);
                    }
                }, new Runnable() {
                    public void run() {
                        final ArrayList<String> names = new ArrayList<String>();
                        try {
                            for (int i = 0; m[0] != null && i < m[0].length(); i++) {
                                JSONObject pr = m[0].getJSONObject(i).optJSONObject("profiles");
                                if (pr != null && pr.has("username")) {
                                    names.add("@" + pr.getString("username"));
                                }
                            }
                        } catch (Exception ignore) {
                        }
                        if (names.size() == 0) {
                            toast("No members yet.");
                            return;
                        }
                        new AlertDialog.Builder(MainActivity.this).setTitle("Members")
                                .setItems(names.toArray(new String[names.size()]),
                                        new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int w) {
                                        showProfile(names.get(w).substring(1), reopen);
                                    }
                                }).show();
                    }
                }, null, st);
            }
        });
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < list.size()) {
                    showPost(list.get(position), reopen);
                }
            }
        });
    }

    // ---------- follow requests (0.9) ----------
    private void showRequests() {
        LinearLayout l = column();
        add(l, title("Follow requests"));
        add(l, sub("People who want to follow your private account.", 12));
        final TextView st = statusText();
        add(l, st);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        l.addView(sv, fill());
        screen(l, -1, toHome);
        st.setText("Loading...");
        final JSONArray[] res = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                res[0] = Api.followRequests();
            }
        }, new Runnable() {
            public void run() {
                box.removeAllViews();
                if (res[0] == null || res[0].length() == 0) {
                    st.setText("No follow requests right now.");
                    return;
                }
                st.setText("");
                for (int i = 0; i < res[0].length(); i++) {
                    try {
                        final JSONObject o = res[0].getJSONObject(i);
                        final String fid = o.optString("follower_id");
                        JSONObject pr = o.optJSONObject("profiles");
                        final String un = pr == null ? "?" : pr.optString("username");
                        LinearLayout card = rowOf();
                        card.setBackgroundDrawable(box(CARD, 10));
                        card.setPadding(dp(10), dp(8), dp(10), dp(8));
                        TextView nm = text("@" + un, 15);
                        nm.setTypeface(null, Typeface.BOLD);
                        card.addView(nm, new LinearLayout.LayoutParams(0, WRAP, 1f));
                        Button acc = small("Accept", true);
                        Button den = small("Deny", false);
                        card.addView(acc, wrapLp());
                        card.addView(den, wrapLp());
                        box.addView(card, wide());
                        acc.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                st.setText("Accepting...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.acceptFollow(fid);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        toast("Accepted @" + un);
                                        showRequests();
                                    }
                                }, null, st);
                            }
                        });
                        den.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                st.setText("Denying...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.denyFollow(fid);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        toast("Denied @" + un);
                                        showRequests();
                                    }
                                }, null, st);
                            }
                        });
                    } catch (Exception ignore) {
                    }
                }
            }
        }, null, st);
    }

    // ---------- messages (0.9) ----------
    private void showMessages() {
        LinearLayout l = column();
        LinearLayout mtop = rowOf();
        TextView mtitle = title("Messages");
        mtop.addView(mtitle, new LinearLayout.LayoutParams(0, WRAP, 1f));
        Button mrefresh = small("Refresh", false);
        mtop.addView(mrefresh, wrapLp());
        l.addView(mtop, new LinearLayout.LayoutParams(MATCH, WRAP));
        mrefresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showMessages();
            }
        });
        add(l, sub("Private chats. Open a profile and tap Message to start a new one.", 12));
        final TextView st = statusText();
        add(l, st);
        final ArrayList<JSONObject> conv = new ArrayList<JSONObject>();
        final ArrayList<String> labels = new ArrayList<String>();
        final ArrayAdapter<String> ad = adapterFor(labels);
        ListView lv = styledList();
        lv.setAdapter(ad);
        l.addView(lv, fill());
        screen(l, -1, toHome);
        st.setText("Loading...");
        final JSONArray[] box = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.conversations();
            }
        }, new Runnable() {
            public void run() {
                conv.clear();
                labels.clear();
                if (box[0] != null) {
                    for (int i = 0; i < box[0].length(); i++) {
                        try {
                            JSONObject o = box[0].getJSONObject(i);
                            conv.add(o);
                            String who = "@" + o.optString("username");
                            String preview = o.optString("last_body", "");
                            if (preview.startsWith("[audio] ")) {
                                preview = "[voice note]";
                            } else if (preview.startsWith("[image] ")) {
                                preview = "[photo]";
                            }
                            if (preview.length() > 40) {
                                preview = preview.substring(0, 40) + "...";
                            }
                            int u = o.optInt("unread", 0);
                            labels.add(who + "   " + timeAgo(o.optString("last_at"))
                                    + (u > 0 ? "   " + u + " new" : "") + "\n"
                                    + (o.optBoolean("last_from_me", false) ? "You: " : "")
                                    + preview);
                        } catch (Exception ignore) {
                        }
                    }
                }
                ad.notifyDataSetChanged();
                st.setText(conv.size() == 0 ? "No messages yet." : "");
                refreshUnread();
            }
        }, null, st);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < conv.size()) {
                    JSONObject o = conv.get(position);
                    showChat(str(o, "other_id"), str(o, "username"), str(o, "avatar_path"));
                }
            }
        });
    }

    private void showChatLegacy(final String otherId, final String otherName,
            final String otherAvatar) {
        final ArrayList<JSONObject> msgs = new ArrayList<JSONObject>();
        final ArrayList<String> lines = new ArrayList<String>();
        LinearLayout l = column();
        LinearLayout top = rowOf();
        Button back = small("Back", false);
        top.addView(back, wrapLp());
        TextView heading = title("@" + otherName);
        heading.setTextSize(20);
        top.addView(heading, new LinearLayout.LayoutParams(0, WRAP, 1f));
        Button profB = small("Profile", false);
        top.addView(profB, wrapLp());
        add(l, top);
        final TextView st = statusText();
        add(l, st);
        final ArrayAdapter<String> ad = new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_1, lines) {
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                TextView t = (TextView) v;
                t.setTextSize(textSize());
                try {
                    JSONObject o = msgs.get(position);
                    boolean mine = o.optString("sender_id").equals(Api.userId);
                    t.setTextColor(mine ? ON_ACCENT : TEXT);
                    t.setBackgroundDrawable(box(mine ? ACCENT_DARK : CARD, 10));
                    t.setPadding(dp(12), dp(8), dp(12), dp(8));
                    t.setGravity(mine ? Gravity.RIGHT : Gravity.LEFT);
                } catch (Exception ignore) {
                }
                return v;
            }
        };
        ListView lv = styledList();
        lv.setAdapter(ad);
        l.addView(lv, fill());
        final EditText boxMsg = field("Write a message",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        boxMsg.setMaxLines(4);
        add(l, boxMsg);
        LinearLayout row = rowOf();
        final Button send = styled("Send", true, 14);
        final Button voice = styled("Voice", false, 14);
        row.addView(send, weighted());
        row.addView(voice, weighted());
        add(l, row);
        final TextView ast = statusText();
        add(l, ast);
        final Runnable reopen = new Runnable() {
            public void run() {
                showChat(otherId, otherName, otherAvatar);
            }
        };
        screen(l, -1, toHome);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showMessages();
            }
        });
        profB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showProfile(otherName, reopen);
            }
        });
        final Runnable load = new Runnable() {
            public void run() {
                final JSONArray[] res = new JSONArray[1];
                async(new Work() {
                    public void run() throws Exception {
                        res[0] = Api.messagesWith(otherId);
                        Api.markConversationRead(otherId);
                    }
                }, new Runnable() {
                    public void run() {
                        msgs.clear();
                        lines.clear();
                        if (res[0] != null) {
                            for (int i = 0; i < res[0].length(); i++) {
                                try {
                                    JSONObject o = res[0].getJSONObject(i);
                                    msgs.add(o);
                                    String body = o.optString("body", "");
                                    if (body.startsWith("[audio] ")) {
                                        body = "[voice note] Tap to play";
                                    }
                                    lines.add(body);
                                } catch (Exception ignore) {
                                }
                            }
                        }
                        ad.notifyDataSetChanged();
                        st.setText(msgs.size() == 0
                                ? "No messages yet. Say hello below." : "Long press your own message to delete it.");
                        refreshUnread();
                    }
                }, null, ast);
            }
        };
        voice.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (recorder == null) {
                    recChat = true;
                    recChatPeer = otherId;
                    recChatDone = reopen;
                }
                toggleRecord(voice, ast);
            }
        });
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = boxMsg.getText().toString().trim();
                if (t.length() == 0) {
                    return;
                }
                send.setEnabled(false);
                ast.setText("Sending...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.sendMessage(otherId, t);
                    }
                }, new Runnable() {
                    public void run() {
                        send.setEnabled(true);
                        boxMsg.setText("");
                        ast.setText("");
                        load.run();
                    }
                }, new Runnable() {
                    public void run() {
                        send.setEnabled(true);
                    }
                }, ast);
            }
        });
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < msgs.size()) {
                    String body = str(msgs.get(position), "body");
                    if (body.startsWith("[audio] ")) {
                        playAudio(body.substring(8), ast);
                    }
                }
            }
        });
        lv.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position,
                    long id) {
                if (position < 0 || position >= msgs.size()) {
                    return true;
                }
                final JSONObject o = msgs.get(position);
                if (!o.optString("sender_id").equals(Api.userId)) {
                    return true;
                }
                new AlertDialog.Builder(MainActivity.this).setTitle("Delete this message?")
                        .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                final long mid = o.optLong("id");
                                msgs.remove(o);
                                chatCache.put(otherId, new ArrayList<JSONObject>(msgs));
                                ad.notifyDataSetChanged();
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.deleteMessage(mid);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        load.run();
                                    }
                                }, null, ast);
                            }
                        }).setNegativeButton("Cancel", null).show();
                return true;
            }
        });
        load.run();
    }

    // ---------- chat 1.0: bubbles, presence, read ticks, photos ----------
    private void showChat(final String otherId, final String otherName, final String otherAvatar) {
        final ArrayList<JSONObject> msgs = new ArrayList<JSONObject>();
        ArrayList<JSONObject> cached = chatCache.get(otherId);
        if (cached != null) {
            for (int i = 0; i < cached.size(); i++) {
                msgs.add(cached.get(i));
            }
        }
        LinearLayout l = column();
        LinearLayout top = rowOf();
        Button back = small("Back", false);
        top.addView(back, wrapLp());
        LinearLayout who = new LinearLayout(this);
        who.setOrientation(LinearLayout.VERTICAL);
        who.setPadding(dp(4), 0, 0, 0);
        TextView heading = text("@" + otherName, 14);
        heading.setTypeface(null, Typeface.BOLD);
        final TextView presence = sub("", 11);
        who.addView(heading);
        who.addView(presence);
        top.addView(who, new LinearLayout.LayoutParams(0, WRAP, 1f));
        Button profB = small("Profile", false);
        top.addView(profB, wrapLp());
        add(l, top);

        final TextView ast = statusText();
        final ArrayAdapter<JSONObject> ad = new ArrayAdapter<JSONObject>(this, 0, msgs) {
            public View getView(int position, View convertView, ViewGroup parent) {
                JSONObject o = getItem(position);
                boolean mine = str(o, "sender_id").equals(Api.userId);
                LinearLayout line = new LinearLayout(MainActivity.this);
                line.setOrientation(LinearLayout.HORIZONTAL);
                line.setPadding(0, dp(2), 0, dp(2));
                line.setGravity(mine ? Gravity.RIGHT : Gravity.LEFT);
                LinearLayout bubble = new LinearLayout(MainActivity.this);
                bubble.setOrientation(LinearLayout.VERTICAL);
                bubble.setBackgroundDrawable(box(mine ? ACCENT : CARD, 14));
                bubble.setPadding(dp(10), dp(6), dp(10), dp(6));
                String body = str(o, "body");
                if (body.startsWith("[audio] ")) {
                    TextView a = text("[voice note]  Tap to play", textSize());
                    a.setTextColor(mine ? ON_ACCENT : TEXT);
                    a.setPadding(0, dp(2), 0, dp(2));
                    bubble.addView(a);
                } else if (body.startsWith("[image] ")) {
                    final String path = body.substring(8);
                    ImageView pic = new ImageView(MainActivity.this);
                    pic.setAdjustViewBounds(true);
                    pic.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    pic.setMinimumWidth(dp(150));
                    pic.setMinimumHeight(dp(90));
                    pic.setBackgroundColor(CARD2);
                    pic.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            showViewer(path, new Runnable() {
                                public void run() {
                                    showChat(otherId, otherName, otherAvatar);
                                }
                            });
                        }
                    });
                    loadImage(path, pic, 420, ast);
                    bubble.addView(pic);
                } else {
                    TextView t = text(body, textSize());
                    t.setTextColor(mine ? ON_ACCENT : TEXT);
                    bubble.addView(t);
                }
                String ts = str(o, "created_at");
                String clock = ts.length() >= 16 ? ts.substring(11, 16) : "";
                String tick = mine ? (str(o, "read_at").length() > 0 ? "  \u2713\u2713" : "  \u2713") : "";
                TextView meta = sub(clock + tick, 9);
                meta.setTextColor(mine ? 0xCCFFFFFF : SUB);
                meta.setGravity(mine ? Gravity.RIGHT : Gravity.LEFT);
                bubble.addView(meta);
                line.addView(bubble, new LinearLayout.LayoutParams(WRAP, WRAP));
                return line;
            }
        };
        ListView lv = styledList();
        lv.setAdapter(ad);
        l.addView(lv, fill());

        final EditText boxMsg = field("Message", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        boxMsg.setMaxLines(3);
        boxMsg.setMinHeight(dp(40));
        LinearLayout inputRow = rowOf();
        inputRow.addView(boxMsg, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final Button send = styled("Send", true, 13);
        inputRow.addView(send, wrapLp());
        add(l, inputRow);
        LinearLayout tools = rowOf();
        final Button voice = small("Voice", false);
        final Button photo = small("Photo", false);
        final Button refresh = small("Refresh", false);
        tools.addView(voice, weighted());
        tools.addView(photo, weighted());
        tools.addView(refresh, weighted());
        add(l, tools);
        add(l, ast);
        ast.setText(msgs.size() == 0 ? "Loading..." : "");
        final Runnable reopen = new Runnable() {
            public void run() {
                showChat(otherId, otherName, otherAvatar);
            }
        };
        screen(l, -1, toHome);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showMessages();
            }
        });
        profB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showProfile(otherName, reopen);
            }
        });
        final Runnable load = new Runnable() {
            public void run() {
                final JSONArray[] res = new JSONArray[1];
                final JSONObject[] pres = new JSONObject[1];
                async(new Work() {
                    public void run() throws Exception {
                        Api.touchLastSeen();
                        res[0] = Api.messagesWith(otherId);
                        try {
                            Api.markConversationRead(otherId);
                        } catch (Exception ignore) {
                        }
                        try {
                            pres[0] = Api.presence(otherId);
                        } catch (Exception ignore) {
                        }
                    }
                }, new Runnable() {
                    public void run() {
                        msgs.clear();
                        if (res[0] != null) {
                            for (int i = 0; i < res[0].length(); i++) {
                                try {
                                    msgs.add(res[0].getJSONObject(i));
                                } catch (Exception ignore) {
                                }
                            }
                        }
                        ad.notifyDataSetChanged();
                        chatCache.put(otherId, new ArrayList<JSONObject>(msgs));
                        if (msgs.size() > 0) {
                            lv.setSelection(msgs.size() - 1);
                        }
                        ast.setText(msgs.size() == 0
                                ? "No messages yet. Say hello below." : "");
                        if (pres[0] != null && pres[0].optBoolean("show_last_seen", true)) {
                            String ls = str(pres[0], "last_seen");
                            if (ls.length() > 0 && ageMinutes(ls) <= 2) {
                                presence.setText("online");
                            } else if (ls.length() > 0) {
                                presence.setText("last seen " + timeAgo(ls));
                            } else {
                                presence.setText("");
                            }
                        } else {
                            presence.setText("");
                        }
                        refreshUnread();
                    }
                }, null, ast);
            }
        };
        voice.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (recorder == null) {
                    recChat = true;
                    recChatPeer = otherId;
                    recChatDone = reopen;
                }
                toggleRecord(voice, ast);
            }
        });
        photo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = ast;
                chatPhotoPeer = otherId;
                pickDone = reopen;
                pickPhoto(REQ_CHAT_PHOTO);
            }
        });
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ast.setText("Loading...");
                load.run();
            }
        });
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = boxMsg.getText().toString().trim();
                if (t.length() == 0) {
                    return;
                }
                send.setEnabled(false);
                ast.setText("Sending...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.sendMessage(otherId, t);
                        Api.touchLastSeen();
                    }
                }, new Runnable() {
                    public void run() {
                        send.setEnabled(true);
                        boxMsg.setText("");
                        ast.setText("");
                        load.run();
                    }
                }, new Runnable() {
                    public void run() {
                        send.setEnabled(true);
                    }
                }, ast);
            }
        });
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < msgs.size()) {
                    String body = str(msgs.get(position), "body");
                    if (body.startsWith("[audio] ")) {
                        playAudio(body.substring(8), ast);
                    } else if (body.startsWith("[image] ")) {
                        showViewer(body.substring(8), reopen);
                    }
                }
            }
        });
        lv.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position,
                    long id) {
                if (position < 0 || position >= msgs.size()) {
                    return true;
                }
                final JSONObject o = msgs.get(position);
                if (!o.optString("sender_id").equals(Api.userId)) {
                    return true;
                }
                new AlertDialog.Builder(MainActivity.this).setTitle("Delete this message?")
                        .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                final long mid = o.optLong("id");
                                msgs.remove(o);
                                chatCache.put(otherId, new ArrayList<JSONObject>(msgs));
                                ad.notifyDataSetChanged();
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.deleteMessage(mid);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        load.run();
                                    }
                                }, null, ast);
                            }
                        }).setNegativeButton("Cancel", null).show();
                return true;
            }
        });
        load.run();
    }

    // ---------- alerts, saved, admin ----------
    private void showAlerts() {
        LinearLayout l = column();
        add(l, title("Notifications"));
        LinearLayout topRow = rowOf();
        Button markB = small("Mark all read", true);
        Button alertRefresh = small("Refresh", false);
        topRow.addView(markB, weighted());
        topRow.addView(alertRefresh, weighted());
        add(l, topRow);
        final TextView st = statusText();
        add(l, st);
        final ArrayList<JSONObject> items = new ArrayList<JSONObject>();
        final ArrayList<String> labels = new ArrayList<String>();
        final ArrayAdapter<String> ad = adapterFor(labels);
        ListView lv = styledList();
        lv.setAdapter(ad);
        l.addView(lv, fill());
        screen(l, -1, toHome);
        st.setText("Loading...");
        final JSONArray[] res = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                res[0] = Api.notifications();
            }
        }, new Runnable() {
            public void run() {
                items.clear();
                labels.clear();
                if (res[0] != null) {
                    for (int i = 0; i < res[0].length(); i++) {
                        try {
                            JSONObject o = res[0].getJSONObject(i);
                            items.add(o);
                            String kind = o.optString("kind");
                            String actor = o.optString("actor_username");
                            String snip = o.optString("post_snippet", "");
                            if (snip.length() > 40) {
                                snip = snip.substring(0, 40) + "...";
                            }
                            String what;
                            if (kind.equals("like")) {
                                what = " liked your post";
                            } else if (kind.equals("reply")) {
                                what = " replied to your post";
                            } else if (kind.equals("follow")) {
                                what = " followed you";
                            } else if (kind.equals("request")) {
                                what = " asked to follow you";
                            } else if (kind.equals("mention")) {
                                what = " mentioned you";
                            } else if (kind.equals("repost")) {
                                what = " reposted your post";
                            } else if (kind.equals("quote")) {
                                what = " quoted your post";
                            } else {
                                what = " " + kind;
                            }
                            String line = (str(o, "read_at").length() == 0 ? "* " : "")
                                    + "@" + actor + what;
                            if (snip.length() > 0 && !kind.equals("follow")
                                    && !kind.equals("request")) {
                                line += ": " + snip;
                            }
                            labels.add(line + "\n" + timeAgo(o.optString("created_at")));
                        } catch (Exception ignore) {
                        }
                    }
                }
                ad.notifyDataSetChanged();
                st.setText(items.size() == 0 ? "No notifications yet." : "");
                async(new Work() {
                    public void run() throws Exception {
                        Api.markNotificationsRead();
                    }
                }, new Runnable() {
                    public void run() {
                        refreshUnread();
                    }
                }, null, null);
            }
        }, null, st);
        markB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                async(new Work() {
                    public void run() throws Exception {
                        Api.markNotificationsRead();
                    }
                }, new Runnable() {
                    public void run() {
                        showAlerts();
                    }
                }, null, st);
            }
        });
        alertRefresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showAlerts();
            }
        });
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= items.size()) {
                    return;
                }
                JSONObject o = items.get(position);
                final long pid = o.optLong("post_id", 0);
                final String kind = o.optString("kind");
                if (pid > 0 && !kind.equals("follow") && !kind.equals("request")) {
                    new Thread(new Runnable() {
                        public void run() {
                            final JSONObject[] box = new JSONObject[1];
                            try {
                                box[0] = Api.getPost(pid);
                            } catch (Exception ignore) {
                            }
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    if (box[0] != null) {
                                        showPost(box[0], toHome);
                                    }
                                }
                            });
                        }
                    }).start();
                } else {
                    showProfile(o.optString("actor_username"), toHome);
                }
            }
        });
    }

    private void showSaved() {
        LinearLayout l = column();
        add(l, title("Saved"));
        final TextView st = statusText();
        add(l, st);
        final ArrayList<JSONObject> list = new ArrayList<JSONObject>();
        ListView lv = styledList();
        final PostAdapter pa = new PostAdapter(list);
        lv.setAdapter(pa);
        l.addView(lv, fill());
        screen(l, -1, toHome);
        final Runnable reopen = new Runnable() {
            public void run() {
                showSaved();
            }
        };
        st.setText("Loading...");
        final ArrayList<JSONObject> tmp = new ArrayList<JSONObject>();
        async(new Work() {
            public void run() throws Exception {
                tmp.addAll(Api.bookmarkPosts());
            }
        }, new Runnable() {
            public void run() {
                fillPosts(null, true, list);
                list.addAll(tmp);
                pa.notifyDataSetChanged();
                st.setText(list.size() == 0
                        ? "Nothing saved yet. Open a post and tap Save." : "");
            }
        }, null, st);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < list.size()) {
                    showPost(list.get(position), reopen);
                }
            }
        });
    }

    private void showAdmin() {
        LinearLayout l = column();
        add(l, title("Admin: reports"));
        add(l, sub("Reports from users. Delete the post, ban the user, or mark it handled.", 12));
        final TextView st = statusText();
        add(l, st);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        l.addView(sv, fill());
        screen(l, -1, toHome);
        st.setText("Loading...");
        final JSONArray[] res = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                res[0] = Api.adminReports();
            }
        }, new Runnable() {
            public void run() {
                box.removeAllViews();
                if (res[0] == null || res[0].length() == 0) {
                    st.setText("No open reports. All clear.");
                    return;
                }
                st.setText("");
                for (int i = 0; i < res[0].length(); i++) {
                    try {
                        final JSONObject o = res[0].getJSONObject(i);
                        final long rid = o.getLong("id");
                        final long pid = o.optLong("post_id", 0);
                        final String uid = str(o, "user_id");
                        LinearLayout card = new LinearLayout(MainActivity.this);
                        card.setOrientation(LinearLayout.VERTICAL);
                        card.setBackgroundDrawable(box(CARD, 10));
                        card.setPadding(dp(10), dp(8), dp(10), dp(8));
                        String reason = str(o, "reason");
                        TextView tv = text("Report: "
                                + (reason.length() == 0 ? "no reason" : reason), 14);
                        tv.setTypeface(null, Typeface.BOLD);
                        card.addView(tv);
                        String info = "From @" + str(o, "reporter_username");
                        if (pid > 0) {
                            info += "\nPost by @" + str(o, "post_author") + ": "
                                    + str(o, "post_snippet");
                        }
                        if (uid.length() > 0 && !o.isNull("user_id")) {
                            info += "\nUser: @" + str(o, "target_username");
                        }
                        card.addView(sub(info, 12));
                        LinearLayout row = rowOf();
                        Button handle = small("Handled", false);
                        row.addView(handle, weighted());
                        if (pid > 0) {
                            Button delP = small("Delete post", true);
                            row.addView(delP, weighted());
                            delP.setOnClickListener(new View.OnClickListener() {
                                public void onClick(View v) {
                                    st.setText("Deleting post...");
                                    async(new Work() {
                                        public void run() throws Exception {
                                            Api.adminDeletePost(pid);
                                            Api.handleReport(rid);
                                        }
                                    }, new Runnable() {
                                        public void run() {
                                            toast("Post deleted.");
                                            showAdmin();
                                        }
                                    }, null, st);
                                }
                            });
                        }
                        if (uid.length() > 0 && !o.isNull("user_id")) {
                            Button ban = small("Ban user", true);
                            row.addView(ban, weighted());
                            ban.setOnClickListener(new View.OnClickListener() {
                                public void onClick(View v) {
                                    st.setText("Banning user...");
                                    async(new Work() {
                                        public void run() throws Exception {
                                            Api.adminSetBanned(uid, true);
                                            Api.handleReport(rid);
                                        }
                                    }, new Runnable() {
                                        public void run() {
                                            toast("User banned.");
                                            showAdmin();
                                        }
                                    }, null, st);
                                }
                            });
                        }
                        card.addView(row);
                        box.addView(card, wide());
                        handle.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                st.setText("Saving...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.handleReport(rid);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        showAdmin();
                                    }
                                }, null, st);
                            }
                        });
                    } catch (Exception ignore) {
                    }
                }
            }
        }, null, st);
    }
}

