package app.chirp.old;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

public class Api {

    static String accessToken;
    static String refreshToken;
    static String username;
    static String userId;
    static SharedPreferences prefs;

    static final String MIN = "Prefer: return=minimal";
    static final String FIELDS =
            "id,author_id,username,body,created_at,like_count,reply_count,liked_by_me,parent_id";

    static void init(Context c) {
        prefs = c.getSharedPreferences("chirp", 0);
        accessToken = prefs.getString("at", null);
        refreshToken = prefs.getString("rt", null);
        username = prefs.getString("un", null);
        userId = prefs.getString("uid", null);
    }

    static void save() {
        prefs.edit().putString("at", accessToken).putString("rt", refreshToken)
                .putString("un", username).putString("uid", userId).commit();
    }

    static void logout() {
        accessToken = null;
        refreshToken = null;
        username = null;
        userId = null;
        prefs.edit().clear().commit();
    }

    static String errText(Http.Resp r) {
        try {
            JSONObject o = new JSONObject(r.body);
            String[] keys = { "error", "msg", "error_description", "message" };
            for (int i = 0; i < keys.length; i++) {
                if (o.has(keys[i])) {
                    return o.getString(keys[i]);
                }
            }
        } catch (Exception ignore) {
        }
        String s = r.body;
        if (s.length() > 150) {
            s = s.substring(0, 150);
        }
        return "HTTP " + r.status + " " + s;
    }

    private static boolean good(Http.Resp r) {
        return r.status >= 200 && r.status < 300;
    }

    private static void check(Http.Resp r) throws Exception {
        if (!good(r)) {
            throw new Exception(errText(r));
        }
    }

    private static void readSession(Http.Resp r, String fallbackName) throws Exception {
        if (r.status != 200 && r.status != 201) {
            throw new Exception(errText(r));
        }
        JSONObject o = new JSONObject(r.body);
        if (!o.has("access_token")) {
            throw new Exception("The server did not return a login. Try again.");
        }
        accessToken = o.getString("access_token");
        refreshToken = o.optString("refresh_token", null);
        String name = fallbackName;
        JSONObject u = o.optJSONObject("user");
        if (u != null) {
            userId = u.optString("id", userId);
            JSONObject m = u.optJSONObject("user_metadata");
            if (m != null && m.has("username")) {
                name = m.getString("username");
            }
        }
        username = name;
        save();
    }

    static void signUp(String name, String password, String email) throws Exception {
        JSONObject b = new JSONObject();
        b.put("action", "signup");
        b.put("username", name);
        b.put("password", password);
        b.put("email", email);
        Http.Resp r = Http.request("POST", "/functions/v1/chirp-auth", null, b.toString(), null);
        readSession(r, name);
    }

    static void signIn(String id, String password) throws Exception {
        JSONObject b = new JSONObject();
        b.put("action", "login");
        b.put("id", id);
        b.put("password", password);
        Http.Resp r = Http.request("POST", "/functions/v1/chirp-auth", null, b.toString(), null);
        readSession(r, id);
    }

    static Http.Resp authed(String method, String path, String json, String extra)
            throws Exception {
        if (accessToken == null) {
            throw new Exception("SESSION_EXPIRED");
        }
        Http.Resp r = Http.request(method, path, accessToken, json, extra);
        if (r.status == 401 && refreshToken != null) {
            Http.Resp rr = Http.request("POST", "/auth/v1/token?grant_type=refresh_token", null,
                    "{\"refresh_token\":\"" + refreshToken + "\"}", null);
            if (rr.status == 200) {
                readSession(rr, username);
                r = Http.request(method, path, accessToken, json, extra);
            } else {
                logout();
                throw new Exception("SESSION_EXPIRED");
            }
        }
        return r;
    }

    // ---------- posts ----------
    static JSONArray feed(String filter) throws Exception {
        Http.Resp r = authed("GET",
                "/rest/v1/post_feed?select=" + FIELDS + "&" + filter + "&limit=40", null, null);
        if (r.status != 200) {
            throw new Exception(errText(r));
        }
        return new JSONArray(r.body);
    }

    static void post(String text, long parentId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("body", text);
        if (parentId > 0) {
            o.put("parent_id", parentId);
        }
        check(authed("POST", "/rest/v1/posts", o.toString(), MIN));
    }

    static void deletePost(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/posts?id=eq." + id, null, MIN));
    }

    // ---------- likes ----------
    static void like(long id) throws Exception {
        JSONObject o = new JSONObject();
        o.put("post_id", id);
        Http.Resp r = authed("POST", "/rest/v1/likes", o.toString(), MIN);
        if (r.status != 409) {
            check(r);
        }
    }

    static void unlike(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/likes?post_id=eq." + id, null, MIN));
    }

    // ---------- profiles and follows ----------
    static JSONObject profile(String name) throws Exception {
        Http.Resp r = authed("GET", "/rest/v1/profile_stats?select=*&username=eq." + name,
                null, null);
        if (r.status != 200) {
            throw new Exception(errText(r));
        }
        JSONArray a = new JSONArray(r.body);
        return a.length() > 0 ? a.getJSONObject(0) : null;
    }

    static void follow(String profileId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("followee_id", profileId);
        Http.Resp r = authed("POST", "/rest/v1/follows", o.toString(), MIN);
        if (r.status != 409) {
            check(r);
        }
    }

    static void unfollow(String profileId) throws Exception {
        check(authed("DELETE", "/rest/v1/follows?followee_id=eq." + profileId, null, MIN));
    }

    static void updateProfile(String name, String displayName, String bio) throws Exception {
        JSONObject o = new JSONObject();
        o.put("display_name", displayName);
        o.put("bio", bio);
        check(authed("PATCH", "/rest/v1/profiles?username=eq." + name, o.toString(), MIN));
    }
}
