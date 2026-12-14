package app.chirp.old;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {

    private interface Work {
        void run() throws Exception;
    }

    private Runnable backAction;
    private final Runnable toFeed = new Runnable() {
        public void run() {
            showFeed();
        }
    };
    private ArrayList<String> items = new ArrayList<String>();
    private ArrayList<JSONObject> posts = new ArrayList<JSONObject>();
    private ArrayAdapter<String> adapter;
    private TextView status;

    // Purple-blue theme (0.6): deep purple at the top fading to blue.
    // All colors/APIs here exist since early Android, so minSdk 8 is safe.
    private static final int THEME_PURPLE_TOP = 0xFF4C1D95;
    private static final int THEME_BLUE_BOTTOM = 0xFF1D4ED8;
    private static final int THEME_BUTTON = 0xFF7C3AED;
    private static final int THEME_TEXT = 0xFFFFFFFF;
    private static final int THEME_TEXT_ACCENT = 0xFFDDD6FE;
    private static final int THEME_FIELD_BG = 0xFFEDE9FE;
    private static final int THEME_FIELD_TEXT = 0xFF1E1B4B;
    private static final int THEME_ROW_BG = 0xFF312E81;

    private GradientDrawable themeBackground() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { THEME_PURPLE_TOP, THEME_BLUE_BOTTOM });
    }

    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setBackgroundDrawable(themeBackground());
        Api.init(this);
        if (Api.accessToken != null) {
            showFeed();
        } else {
            showLogin();
        }
    }

    public void onBackPressed() {
        if (backAction != null) {
            backAction.run();
        } else {
            super.onBackPressed();
        }
    }

    // ---------- small helpers ----------
    private void go(View v, Runnable back) {
        backAction = back;
        setContentView(v);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(12, 12, 12, 12);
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
        b.setBackgroundColor(THEME_BUTTON);
        b.setTextColor(THEME_TEXT);
        return b;
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setBackgroundColor(THEME_FIELD_BG);
        e.setTextColor(THEME_FIELD_TEXT);
        return e;
    }

    private EditText multiline(String hint, int max) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setMinLines(2);
        e.setBackgroundColor(THEME_FIELD_BG);
        e.setTextColor(THEME_FIELD_TEXT);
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

    private String describe(JSONObject o) {
        String body = str(o, "body");
        if (body.length() > 160) {
            body = body.substring(0, 160) + "...";
        }
        return "@" + str(o, "username") + "   " + timeAgo(str(o, "created_at")) + "\n"
                + body + "\nlikes: " + o.optInt("like_count", 0) + "   replies: "
                + o.optInt("reply_count", 0);
    }

    private ArrayAdapter<String> adapterFor(ArrayList<String> list) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, list) {
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                ((TextView) v).setTextSize(14);
                ((TextView) v).setTextColor(THEME_TEXT);
                v.setBackgroundColor(THEME_ROW_BG);
                v.setPadding(12, 12, 12, 12);
                return v;
            }
        };
    }

    private void fillList(JSONArray a, ArrayList<JSONObject> store, ArrayList<String> labels,
            ArrayAdapter<String> ad) {
        store.clear();
        labels.clear();
        if (a != null) {
            try {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    store.add(o);
                    labels.add(describe(o));
                }
            } catch (Exception ignore) {
            }
        }
        ad.notifyDataSetChanged();
    }

    // Runs work in the background, then runs ok (or fail + shows the error) on the screen thread.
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
                                err.setText("Error: " + ex.getMessage());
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

    // ---------- Login / sign up ----------
    private void showLogin() {
        LinearLayout l = column();
        final EditText user = field("Username (or email to log in)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        final EditText pass = field("Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText email = field("Email (optional, new accounts only)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        final TextView msg = text("", 14);
        final Button login = button("Log in");
        final Button signup = button("Create account");
        TextView note = text("TEST VERSION: the connection is not fully verified yet. "
                + "Use a throwaway password, not one you use elsewhere.", 12);

        l.addView(text("Chirp", 30));
        l.addView(user);
        l.addView(pass);
        l.addView(email);
        l.addView(login);
        l.addView(signup);
        l.addView(msg);
        l.addView(note);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundDrawable(themeBackground());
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
                msg.setText("Logging in (takes a few seconds)...");
                runAuth(false, id, p, "", msg, login, signup);
            }
        });

        signup.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String u = user.getText().toString().trim().toLowerCase();
                String p = pass.getText().toString();
                String contact = email.getText().toString().trim();
                if (!u.matches("[a-z0-9_]{3,20}")) {
                    msg.setText("Username: 3 to 20 letters, numbers or underscores.");
                    return;
                }
                if (p.length() < 6) {
                    msg.setText("Password must be at least 6 characters.");
                    return;
                }
                if (contact.length() > 0 && contact.indexOf('@') < 0) {
                    msg.setText("That email does not look right. Leave it empty or fix it.");
                    return;
                }
                msg.setText("Creating account (takes a few seconds)...");
                runAuth(true, u, p, contact, msg, login, signup);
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
            }
        }, new Runnable() {
            public void run() {
                showFeed();
            }
        }, new Runnable() {
            public void run() {
                b1.setEnabled(true);
                b2.setEnabled(true);
            }
        }, msg);
    }

    // ---------- Timeline ----------
    private void showFeed() {
        items.clear();
        posts.clear();
        LinearLayout l = column();
        l.addView(text("Signed in as @" + Api.username, 14));

        final EditText compose = multiline("What's happening? (up to 1000 characters)", 1000);
        final Button post = button("Post");
        Button refresh = button("Refresh");
        Button me = button("My profile");
        Button out = button("Log out");
        LinearLayout row1 = rowOf();
        row1.addView(post, weighted());
        row1.addView(refresh, weighted());
        LinearLayout row2 = rowOf();
        row2.addView(me, weighted());
        row2.addView(out, weighted());

        status = text("", 13);
        ListView list = new ListView(this);
        adapter = adapterFor(items);
        list.setAdapter(adapter);

        l.addView(compose);
        l.addView(row1);
        l.addView(row2);
        l.addView(status);
        l.addView(list, fill());
        go(l, null);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < posts.size()) {
                    showPost(posts.get(position), toFeed);
                }
            }
        });

        post.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = compose.getText().toString().trim();
                if (t.length() == 0) {
                    return;
                }
                post.setEnabled(false);
                status.setText("Posting...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.post(t, 0);
                    }
                }, new Runnable() {
                    public void run() {
                        compose.setText("");
                        post.setEnabled(true);
                        refreshFeed();
                    }
                }, new Runnable() {
                    public void run() {
                        post.setEnabled(true);
                    }
                }, status);
            }
        });

        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                refreshFeed();
            }
        });

        me.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showProfile(Api.username, toFeed);
            }
        });

        out.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Api.logout();
                showLogin();
            }
        });

        refreshFeed();
    }

    private void refreshFeed() {
        status.setText("Loading...");
        final JSONArray[] box = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.feed("parent_id=is.null&order=created_at.desc");
            }
        }, new Runnable() {
            public void run() {
                fillList(box[0], posts, items, adapter);
                status.setText(posts.size() == 0 ? "No posts yet. Be the first!"
                        : "Tap a post to like or reply.");
            }
        }, null, status);
    }

    // ---------- One post: like, reply, delete ----------
    private void showPost(final JSONObject p, final Runnable back) {
        final long id = p.optLong("id");
        final String author = str(p, "username");
        final boolean[] liked = { p.optBoolean("liked_by_me", false) };
        final int[] likes = { p.optInt("like_count", 0) };

        LinearLayout l = column();
        l.addView(text("@" + author + "   " + timeAgo(str(p, "created_at")), 14));
        l.addView(text(str(p, "body"), 18));
        final TextView st = text("", 13);

        final Button like = button("");
        final Runnable relabel = new Runnable() {
            public void run() {
                like.setText((liked[0] ? "Unlike" : "Like") + " (" + likes[0] + ")");
            }
        };
        relabel.run();
        Button profile = button("@" + author);
        Button backBtn = button("Back");
        LinearLayout row = rowOf();
        row.addView(like, weighted());
        row.addView(profile, weighted());
        row.addView(backBtn, weighted());
        l.addView(row);

        if (author.equals(Api.username)) {
            Button del = button("Delete this post");
            l.addView(del);
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    st.setText("Deleting...");
                    async(new Work() {
                        public void run() throws Exception {
                            Api.deletePost(id);
                        }
                    }, new Runnable() {
                        public void run() {
                            back.run();
                        }
                    }, null, st);
                }
            });
        }

        l.addView(st);
        l.addView(text("Replies", 14));
        final ArrayList<JSONObject> rPosts = new ArrayList<JSONObject>();
        final ArrayList<String> rItems = new ArrayList<String>();
        final ArrayAdapter<String> rAdapter = adapterFor(rItems);
        ListView rl = new ListView(this);
        rl.setAdapter(rAdapter);
        l.addView(rl, fill());
        final EditText reply = multiline("Write a reply (up to 500 characters)", 500);
        final Button send = button("Reply");
        l.addView(reply);
        l.addView(send);
        go(l, back);

        final Runnable loadReplies = new Runnable() {
            public void run() {
                final JSONArray[] box = new JSONArray[1];
                async(new Work() {
                    public void run() throws Exception {
                        box[0] = Api.feed("parent_id=eq." + id + "&order=created_at.asc");
                    }
                }, new Runnable() {
                    public void run() {
                        fillList(box[0], rPosts, rItems, rAdapter);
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
                showProfile(author, new Runnable() {
                    public void run() {
                        showPost(p, back);
                    }
                });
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
                        Api.post(t, id);
                    }
                }, new Runnable() {
                    public void run() {
                        reply.setText("");
                        send.setEnabled(true);
                        st.setText("");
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
                if (position >= 0 && position < rPosts.size()) {
                    showPost(rPosts.get(position), new Runnable() {
                        public void run() {
                            showPost(p, back);
                        }
                    });
                }
            }
        });

        loadReplies.run();
    }

    // ---------- Profile ----------
    private void showProfile(final String name, final Runnable back) {
        LinearLayout l = column();
        l.addView(text("@" + name, 22));
        final TextView info = text("Loading...", 14);
        final TextView st = text("", 13);
        final Button follow = button("Follow");
        final Button edit = button("Edit profile");
        follow.setVisibility(View.GONE);
        edit.setVisibility(View.GONE);
        Button backBtn = button("Back");
        final ArrayList<JSONObject> pPosts = new ArrayList<JSONObject>();
        final ArrayList<String> pItems = new ArrayList<String>();
        final ArrayAdapter<String> pAdapter = adapterFor(pItems);
        ListView pl = new ListView(this);
        pl.setAdapter(pAdapter);
        l.addView(info);
        l.addView(follow);
        l.addView(edit);
        l.addView(backBtn);
        l.addView(st);
        l.addView(pl, fill());
        go(l, back);

        final JSONObject[] prof = new JSONObject[1];
        final JSONArray[] feed = new JSONArray[1];
        final boolean[] following = new boolean[1];
        final int[] followers = new int[1];

        final Runnable render = new Runnable() {
            public void run() {
                JSONObject o = prof[0];
                String dn = str(o, "display_name");
                String bio = str(o, "bio");
                String s = "";
                if (dn.length() > 0) {
                    s += dn + "\n";
                }
                if (bio.length() > 0) {
                    s += bio + "\n";
                }
                s += "followers: " + followers[0] + "   following: "
                        + o.optInt("following", 0) + "   posts: " + o.optInt("posts", 0);
                info.setText(s);
                follow.setText(following[0] ? "Unfollow" : "Follow");
            }
        };

        async(new Work() {
            public void run() throws Exception {
                prof[0] = Api.profile(name);
                if (prof[0] != null) {
                    feed[0] = Api.feed("author_id=eq." + prof[0].getString("id")
                            + "&parent_id=is.null&order=created_at.desc");
                }
            }
        }, new Runnable() {
            public void run() {
                if (prof[0] == null) {
                    info.setText("No such user.");
                    return;
                }
                following[0] = prof[0].optBoolean("i_follow", false);
                followers[0] = prof[0].optInt("followers", 0);
                render.run();
                if (name.equals(Api.username)) {
                    edit.setVisibility(View.VISIBLE);
                } else {
                    follow.setVisibility(View.VISIBLE);
                }
                fillList(feed[0], pPosts, pItems, pAdapter);
            }
        }, null, st);

        follow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] == null) {
                    return;
                }
                final String pid = prof[0].optString("id");
                final boolean want = !following[0];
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
                        following[0] = want;
                        followers[0] += want ? 1 : -1;
                        render.run();
                        follow.setEnabled(true);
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
                if (prof[0] == null) {
                    return;
                }
                showEditProfile(prof[0], new Runnable() {
                    public void run() {
                        showProfile(name, back);
                    }
                });
            }
        });

        backBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                back.run();
            }
        });

        pl.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long rid) {
                if (position >= 0 && position < pPosts.size()) {
                    showPost(pPosts.get(position), new Runnable() {
                        public void run() {
                            showProfile(name, back);
                        }
                    });
                }
            }
        });
    }

    private void showEditProfile(final JSONObject prof, final Runnable done) {
        LinearLayout l = column();
        l.addView(text("Edit your profile", 20));
        final EditText dn = field("Display name", InputType.TYPE_CLASS_TEXT);
        dn.setText(str(prof, "display_name"));
        dn.setFilters(new InputFilter[] { new InputFilter.LengthFilter(40) });
        final EditText bio = multiline("Bio (up to 200 characters)", 200);
        bio.setText(str(prof, "bio"));
        final TextView st = text("", 13);
        final Button save = button("Save");
        Button cancel = button("Cancel");
        l.addView(dn);
        l.addView(bio);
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
                final String d = dn.getText().toString().trim();
                final String b = bio.getText().toString().trim();
                save.setEnabled(false);
                st.setText("Saving...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.updateProfile(Api.username, d, b);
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
}
