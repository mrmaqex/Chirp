package app.chirp.old;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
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

    // Purple-blue theme (0.6, polished in 0.7): deep purple at the top
    // fading to blue. All colors/APIs here exist since early Android,
    // so minSdk 8 is safe.
    private static final int THEME_PURPLE_TOP = 0xFF4C1D95;
    private static final int THEME_BLUE_BOTTOM = 0xFF1D4ED8;
    private static final int THEME_BUTTON = 0xFF7C3AED;
    private static final int THEME_TEXT = 0xFFFFFFFF;
    private static final int THEME_TEXT_ACCENT = 0xFFDDD6FE;
    private static final int THEME_FIELD_BG = 0xFFEDE9FE;
    private static final int THEME_FIELD_TEXT = 0xFF1E1B4B;
    private static final int THEME_ROW_BG = 0xFF312E81;
    private static final int THEME_BADGE = 0xFF60A5FA;
    private static final int[] AVATAR_COLORS = {
        0xFF7C3AED, 0xFF2563EB, 0xFF6D28D9, 0xFF1D4ED8, 0xFF5B21B6, 0xFF3730A3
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

    private GradientDrawable themeBackground() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { THEME_PURPLE_TOP, THEME_BLUE_BOTTOM });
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

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dip(12), dip(12), dip(12), dip(12));
        l.setBackgroundDrawable(themeBackground());
        return l;
    }

    private LinearLayout rowOf() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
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

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(size >= 22 ? THEME_TEXT_ACCENT : THEME_TEXT);
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(16);
        b.setTextColor(THEME_TEXT);
        b.setBackgroundColor(THEME_BUTTON);
        b.setPadding(dip(14), dip(10), dip(14), dip(10));
        return b;
    }

    private Button smallButton(String s) {
        Button b = button(s);
        b.setTextSize(13);
        b.setPadding(dip(10), dip(7), dip(10), dip(7));
        return b;
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setTextColor(THEME_FIELD_TEXT);
        e.setBackgroundColor(THEME_FIELD_BG);
        e.setPadding(dip(8), dip(8), dip(8), dip(8));
        return e;
    }

    private EditText multiline(String hint, int max) {
        EditText e = field(hint, InputType.TYPE_CLASS_TEXT);
        e.setMinLines(2);
        e.setGravity(Gravity.TOP);
        e.setFilters(new InputFilter[] { new InputFilter.LengthFilter(max) });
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

    // "@name [blue check]  .  time" with the name bold.
    private SpannableString nameText(String name, String extra) {
        String s = "@" + name;
        if (isVerified(name)) {
            s += " \u2713";
        }
        if (extra != null && extra.length() > 0) {
            s += "  \u00B7  " + extra;
        }
        SpannableString sp = new SpannableString(s);
        sp.setSpan(new StyleSpan(Typeface.BOLD), 0, 1 + name.length(),
                SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (isVerified(name)) {
            int at = 1 + name.length() + 1;
            sp.setSpan(new ForegroundColorSpan(THEME_BADGE), at, at + 1,
                    SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sp;
    }

    private String friendly(String m) {
        if (m == null) {
            return "Something went wrong. Try again.";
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
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d = in.parse(ts.substring(0, 19));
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
        } catch (Exception e) {
            return ts;
        }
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

    // Avatar box: initial letter on a purple/blue tile; Photo replaces it
    // once the profile picture has downloaded (or stays hidden if the
    // server has no avatar_url yet).
    private FrameLayout makeAvatar(String name, String url, int sizeDip) {
        int px = dip(sizeDip);
        FrameLayout f = new FrameLayout(this);
        f.setLayoutParams(new LinearLayout.LayoutParams(px, px));
        int color = AVATAR_COLORS[Math.abs(name == null ? 0 : name.hashCode())
                % AVATAR_COLORS.length];
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dip(10));
        g.setColor(color);
        TextView initial = new TextView(this);
        initial.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        String letter = (name == null || name.length() == 0) ? "?"
                : name.substring(0, 1).toUpperCase(Locale.US);
        initial.setText(letter);
        initial.setTextSize(sizeDip / 2);
        initial.setTypeface(Typeface.DEFAULT_BOLD);
        initial.setGravity(Gravity.CENTER);
        initial.setTextColor(THEME_TEXT);
        initial.setBackgroundDrawable(g);
        f.addView(initial);
        ImageView iv = new ImageView(this);
        iv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setVisibility(View.GONE);
        f.addView(iv);
        if (url != null && url.length() > 0) {
            loadImageInto(url, iv, 192);
        }
        return f;
    }

    // ---------- likes ----------

    private String likeLabel(JSONObject p) {
        boolean liked = p.optBoolean("liked_by_me", false);
        return (liked ? "\u2665 " : "\u2661 ") + p.optInt("like_count", 0);
    }

    private void relabelLike(Button b, JSONObject p) {
        boolean liked = p.optBoolean("liked_by_me", false);
        b.setText(likeLabel(p));
        b.setTextColor(liked ? THEME_TEXT_ACCENT : THEME_TEXT);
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
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dip(10), dip(10), dip(10), dip(10));
        card.setBackgroundColor(THEME_ROW_BG);

        LinearLayout top = rowOf();
        FrameLayout av = makeAvatar(author, str(p, "avatar_url"), 48);
        av.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (author.length() > 0) {
                    showProfile(author, back);
                }
            }
        });
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView nameT = new TextView(this);
        nameT.setText(nameText(author, timeAgo(str(p, "created_at"))));
        nameT.setTextSize(16);
        nameT.setTextColor(THEME_TEXT);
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
        TextView bodyT = text(bodyText, 16);
        right.addView(nameT);
        right.addView(bodyT);
        top.addView(av);
        top.addView(right);
        card.addView(top);

        String img = str(p, "image_url");
        if (img.length() > 0) {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            loadImageInto(img, iv, 640);
            card.addView(iv, wrapBox(0, 8, 0, 0));
        }

        LinearLayout actions = rowOf();
        final Button likeB = smallButton(likeLabel(p));
        relabelLike(likeB, p);
        likeB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toggleLike(likeB, p, feedStatus, null);
            }
        });
        Button replyB = smallButton("Reply (" + p.optInt("reply_count", 0) + ")");
        replyB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showPost(p, back);
            }
        });
        actions.addView(likeB);
        actions.addView(replyB, wrapBox(8, 0, 0, 0));
        if (prefShowViews() && p.has("views")) {
            TextView vt = text("Views " + p.optLong("views", 0), 13);
            vt.setPadding(dip(10), dip(6), 0, 0);
            actions.addView(vt);
        }
        card.addView(actions, wrapBox(0, 6, 0, 0));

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
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dip(6);
                container.addView(makePostRow(arr.getJSONObject(i), back), lp);
            } catch (Exception ignore) {
            }
        }
    }

    private View makeGuestRow(JSONObject g) {
        String nick = str(g, "nickname");
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dip(10), dip(10), dip(10), dip(10));
        card.setBackgroundColor(THEME_ROW_BG);
        LinearLayout top = rowOf();
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView nameT = new TextView(this);
        nameT.setText(nameText(nick, timeAgo(str(g, "created_at"))));
        nameT.setTextSize(16);
        nameT.setTextColor(THEME_TEXT);
        TextView bodyT = text(str(g, "body"), 16);
        TextView tag = text("Guest post (no account)", 12);
        tag.setTextColor(THEME_TEXT_ACCENT);
        right.addView(nameT);
        right.addView(bodyT);
        right.addView(tag);
        top.addView(makeAvatar(nick, "", 48));
        top.addView(right);
        card.addView(top);
        return card;
    }

    private View makePersonRow(final JSONObject pr, final Runnable back) {
        final String name = str(pr, "username");
        LinearLayout row = rowOf();
        row.setPadding(dip(10), dip(10), dip(10), dip(10));
        row.setBackgroundColor(THEME_ROW_BG);
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView nameT = new TextView(this);
        nameT.setText(nameText(name, ""));
        nameT.setTextSize(17);
        nameT.setTextColor(THEME_TEXT);
        String sub = str(pr, "display_name");
        if (name.equals(Api.username)) {
            sub += (sub.length() > 0 ? "  " : "") + "(You)";
        }
        String bio = str(pr, "bio");
        if (bio.length() > 0) {
            sub += (sub.length() > 0 ? "\n" : "") + bio;
        }
        TextView subT = text(sub, 13);
        right.addView(nameT);
        right.addView(subT);
        row.addView(makeAvatar(name, str(pr, "avatar_url"), 48));
        row.addView(right);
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
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dip(6);
                container.addView(makePersonRow(arr.getJSONObject(i), back), lp);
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
        return sv;
    }

    private LinearLayout listColumn() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private Button backButton(final Runnable back) {
        Button b = button("Back");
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
        l.addView(text("Chirp", 28));
        final EditText user = field("Username or email",
                InputType.TYPE_CLASS_TEXT);
        final EditText pass = field("Password (min 6 characters)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText email = field("Email (only for sign up)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        final TextView msg = text("", 14);
        Button login = button("Log in");
        Button signup = button("Sign up");
        Button forgot = button("Forgot password?");
        Button guest = button("Post as guest (no account)");
        CheckBox showPass = new CheckBox(this);
        showPass.setText("Show password");
        showPass.setTextColor(THEME_TEXT);
        showPass.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                pass.setInputType(checked ? InputType.TYPE_CLASS_TEXT
                        : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
        });
        l.addView(user);
        l.addView(pass);
        l.addView(showPass);
        l.addView(email);
        l.addView(login);
        l.addView(signup);
        l.addView(forgot);
        l.addView(guest);
        l.addView(text("New here? Type a username, email and password, then Sign up. "
                + "Already have an account? Log in.", 13));
        l.addView(msg);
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
                        msg.setText("If that email has an account, a reset email is on "
                                + "its way. Check your inbox (needs Supabase email on).");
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
        l.addView(text("Post as guest", 24));
        l.addView(text("No account needed. Pick a nickname and post, IRC-style. "
                + "Guests cannot like, follow or edit a profile.", 14));
        final EditText nick = field("Guest nickname (3-20 letters/numbers/_)",
                InputType.TYPE_CLASS_TEXT);
        if (Api.username != null) {
            nick.setText(Api.username);
        }
        final EditText body = multiline("What's happening? (up to 1000 characters)", 1000);
        final TextView st = text("", 14);
        Button post = button("Post as guest");
        l.addView(nick);
        l.addView(body);
        l.addView(post);
        if (back != null) {
            l.addView(backButton(back));
        }
        l.addView(st);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundDrawable(themeBackground());
        sv.addView(l);
        go(sv, back);

        post.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String n = nick.getText().toString().trim();
                final String t = body.getText().toString().trim();
                if (!n.matches("[A-Za-z0-9_]{3,20}")) {
                    st.setText("Nickname must be 3-20 letters/numbers/_ .");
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
                        st.setText("Guest post sent. Thank you! "
                                + "(Logged-in users see it in the Guests tab.)");
                    }
                }, null, st);
            }
        });
    }

    // ---------- Feed ----------

    private void setTabStyles(Button[] tabs, int active) {
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setTextColor(i == active ? THEME_TEXT_ACCENT : THEME_TEXT);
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
        LinearLayout root = column();

        LinearLayout header = rowOf();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(text("Chirp", 26), weighted());
        Button refresh = button("\u21BB");
        refresh.setContentDescription("Refresh");
        refresh.setLayoutParams(new LinearLayout.LayoutParams(dip(52), dip(52)));
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                refreshFeed();
            }
        });
        Button menu = button("\u2630 Menu");
        menu.setContentDescription("Menu");
        menu.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showMainMenu();
            }
        });
        header.addView(refresh);
        LinearLayout.LayoutParams menuLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dip(52));
        menuLp.leftMargin = dip(8);
        header.addView(menu, menuLp);
        root.addView(header);

        TextView signed = text("Signed in as @" + Api.username
                + (isVerified(Api.username) ? " \u2713" : ""), 13);
        signed.setTextColor(THEME_TEXT_ACCENT);
        root.addView(signed);

        LinearLayout tabs = rowOf();
        final Button allB = smallButton("All posts");
        final Button follB = smallButton("Following");
        final Button guestB = smallButton("Guests");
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
        tabs.addView(allB, weighted());
        tabs.addView(follB, weighted());
        tabs.addView(guestB, weighted());
        setTabStyles(tabArr, feedTab);
        root.addView(tabs, wrapBox(0, 8, 0, 0));

        final EditText box = multiline("What's happening? (up to 1000 characters)", 1000);
        feedPhotoPreview = new ImageView(this);
        feedPhotoPreview.setAdjustViewBounds(true);
        feedPhotoPreview.setVisibility(View.GONE);
        feedPhotoBtn = button("Photo");
        final Button postBtn = button("Post");
        feedStatus = text("", 13);
        root.addView(box, wrapBox(0, 8, 0, 0));
        root.addView(feedPhotoPreview, wrapBox(0, 6, 0, 0));
        LinearLayout btnRow = rowOf();
        btnRow.addView(feedPhotoBtn, weighted());
        btnRow.addView(postBtn, weighted());
        root.addView(btnRow, wrapBox(0, 6, 0, 0));
        root.addView(feedStatus);

        feedPostsCol = listColumn();
        root.addView(scrollWith(feedPostsCol));
        go(root, null);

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
                            feedPhotoBtn.setText("Photo chosen - tap to remove");
                        }
                    }
                });
            }
        });

        postBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = box.getText().toString().trim();
                if (t.length() == 0 && pendingPostPhoto == null) {
                    feedStatus.setText("Write something first (or attach a photo).");
                    return;
                }
                final byte[] photo = pendingPostPhoto;
                postBtn.setEnabled(false);
                feedStatus.setText("Posting...");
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
                        refreshFeed();
                    }
                }, new Runnable() {
                    public void run() {
                        postBtn.setEnabled(true);
                    }
                }, feedStatus);
            }
        });

        clearPendingPhoto();
        refreshFeed();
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
                                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT);
                                lp.bottomMargin = dip(6);
                                c.addView(makeGuestRow(a.getJSONObject(i)), lp);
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
                        follEmpty[0] = "You are not following anyone yet. "
                                + "Use Menu > People to follow, then Follow someone.";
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
            "New post (top)",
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
        root.addView(text("Search people", 24));
        final EditText q = field("Username or name (at least 2 letters)",
                InputType.TYPE_CLASS_TEXT);
        Button btn = button("Search");
        final TextView st = text("", 14);
        final LinearLayout col = listColumn();
        root.addView(q);
        root.addView(btn);
        root.addView(st);
        root.addView(scrollWith(col));
        go(root, back);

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
        root.addView(text("People to follow", 24));
        root.addView(text("Tap a person to see their profile and Follow them.", 13));
        final TextView st = text("Loading...", 14);
        final LinearLayout col = listColumn();
        root.addView(st);
        root.addView(scrollWith(col));
        go(root, back);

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
        root.addView(text((followingMine ? "Following" : "Followers") + " of @" + name, 24));
        final TextView st = text("Loading...", 14);
        final LinearLayout col = listColumn();
        root.addView(st);
        root.addView(scrollWith(col));
        go(root, back);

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

        LinearLayout root = column();
        LinearLayout top = rowOf();
        FrameLayout av = makeAvatar(author, str(p, "avatar_url"), 56);
        av.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (author.length() > 0) {
                    showProfile(author, self[0]);
                }
            }
        });
        TextView nameT = new TextView(this);
        nameT.setText(nameText(author, timeAgo(str(p, "created_at"))));
        nameT.setTextSize(19);
        nameT.setTextColor(THEME_TEXT);
        nameT.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (author.length() > 0) {
                    showProfile(author, self[0]);
                }
            }
        });
        top.addView(av);
        top.addView(nameT, weighted());
        root.addView(top);

        root.addView(text(str(p, "body"), 18), wrapBox(0, 10, 0, 0));
        String img = str(p, "image_url");
        if (img.length() > 0) {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            loadImageInto(img, iv, 800);
            root.addView(iv, wrapBox(0, 8, 0, 0));
        }

        final TextView stats = text(statsLine(p), 14);
        root.addView(stats, wrapBox(0, 8, 0, 0));

        final TextView st = text("", 13);
        LinearLayout actions = rowOf();
        final Button likeB = smallButton(likeLabel(p));
        relabelLike(likeB, p);
        likeB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toggleLike(likeB, p, st, new Runnable() {
                    public void run() {
                        stats.setText(statsLine(p));
                    }
                });
            }
        });
        Button profileB = smallButton("View profile");
        profileB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (author.length() > 0) {
                    showProfile(author, self[0]);
                }
            }
        });
        actions.addView(likeB);
        actions.addView(profileB, wrapBox(8, 0, 0, 0));
        actions.addView(backButton(back), wrapBox(8, 0, 0, 0));
        root.addView(actions, wrapBox(0, 6, 0, 0));

        if (author.equals(Api.username)) {
            Button del = smallButton("Delete this post");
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
                    }, null, st);
                }
            });
            root.addView(del, wrapBox(0, 8, 0, 0));
        }

        root.addView(text("Replies", 16), wrapBox(0, 12, 0, 0));
        root.addView(st);
        final LinearLayout repliesCol = listColumn();
        root.addView(scrollWith(repliesCol));

        final EditText replyBox = multiline("Write a reply (up to 1000 characters)", 1000);
        Button send = button("Reply");
        LinearLayout sendRow = rowOf();
        sendRow.addView(replyBox, weighted());
        sendRow.addView(send, wrapBox(8, 0, 0, 0));
        root.addView(sendRow, wrapBox(0, 6, 0, 0));
        go(root, back);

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

        LinearLayout root = column();
        LinearLayout top = rowOf();
        final FrameLayout av = makeAvatar(name, "", 64);
        final ImageView avImg = (ImageView) av.getChildAt(1);
        TextView nameT = new TextView(this);
        nameT.setText(nameText(name, ""));
        nameT.setTextSize(22);
        nameT.setTextColor(THEME_TEXT);
        top.addView(av);
        top.addView(nameT, weighted());
        root.addView(top);

        final TextView info = text("", 15);
        root.addView(info, wrapBox(0, 8, 0, 0));

        final Button followersB = smallButton("Followers");
        final Button followingB = smallButton("Following");
        final TextView postsT = text("", 14);
        LinearLayout statsRow = rowOf();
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
        statsRow.addView(followingB, wrapBox(8, 0, 0, 0));
        statsRow.addView(postsT, wrapBox(10, 6, 0, 0));
        root.addView(statsRow, wrapBox(0, 8, 0, 0));

        final TextView st = text("", 13);
        final boolean isMe = name.equals(Api.username);
        final Button followB = button("Follow");
        final Button editB = button("Edit profile");
        final Button photoB = button("Change profile photo");
        followB.setVisibility(isMe ? View.GONE : View.VISIBLE);
        editB.setVisibility(isMe ? View.VISIBLE : View.GONE);
        photoB.setVisibility(isMe ? View.VISIBLE : View.GONE);
        root.addView(followB, wrapBox(0, 8, 0, 0));
        root.addView(editB, wrapBox(0, 8, 0, 0));
        root.addView(photoB, wrapBox(0, 8, 0, 0));
        root.addView(st);

        final LinearLayout postsCol = listColumn();
        root.addView(scrollWith(postsCol));
        root.addView(backButton(back));
        go(root, back);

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
                    s += web + "\n";
                }
                if (isVerified(name)) {
                    s += "Verified account - this is the owner of Chirp.";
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
        l.addView(text("Edit profile", 24));
        l.addView(text("Profile photo: use \"Change profile photo\" on your profile. "
                + "Extra fields (location/website) appear here after the server "
                + "setup in supabase/README.md.", 13));
        final EditText dn = field("Display name (up to 40 characters)",
                InputType.TYPE_CLASS_TEXT);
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
        final TextView st = text("", 13);
        final Button save = button("Save");
        Button cancel = button("Cancel");
        l.addView(dn);
        l.addView(bio);
        if (hasLoc) {
            l.addView(loc);
        }
        if (hasWeb) {
            l.addView(web);
        }
        LinearLayout row = rowOf();
        row.addView(save, weighted());
        row.addView(cancel, weighted());
        l.addView(row);
        l.addView(st);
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
        l.addView(text("Account settings", 24));
        TextView who = new TextView(this);
        who.setText(nameText(Api.username, ""));
        who.setTextSize(18);
        who.setTextColor(THEME_TEXT);
        l.addView(who);
        if (isVerified(Api.username)) {
            l.addView(text("Verified owner account.", 13));
        }
        l.addView(text("Change password", 16), wrapBox(0, 12, 0, 0));
        final EditText newPass = field("New password (min 6 characters)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        CheckBox showPass = new CheckBox(this);
        showPass.setText("Show password");
        showPass.setTextColor(THEME_TEXT);
        showPass.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                newPass.setInputType(checked ? InputType.TYPE_CLASS_TEXT
                        : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
        });
        final Button changePw = button("Change password");
        final TextView st = text("", 14);
        l.addView(newPass);
        l.addView(showPass);
        l.addView(changePw);

        l.addView(text("Preferences on this phone", 16), wrapBox(0, 12, 0, 0));
        final CheckBox showViews = new CheckBox(this);
        showViews.setText("Show view counts in feed");
        showViews.setTextColor(THEME_TEXT);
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
        compact.setTextColor(THEME_TEXT);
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

        Button guestB = button("Guest posting");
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
        Button logout = button("Log out");
        logout.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Api.logout();
                showLogin();
            }
        });
        l.addView(guestB, wrapBox(0, 12, 0, 0));
        l.addView(logout);
        l.addView(backButton(back));
        l.addView(st);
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
