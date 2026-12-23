package app.chirp.old;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;

import org.json.JSONArray;
import org.json.JSONObject;

public class Api {

    static String accessToken;
    static String refreshToken;
    static String username;
    static String userId;
    static SharedPreferences prefs;

    static final int VERSION_CODE = 15;
    static final String VERSION_NAME = "1.1";
    static final String BUCKET = "post-images";
    static long lastFresh;

    static final String MIN = "Prefer: return=minimal";
    static final String FIELDS = "id,author_id,username,display_name,avatar_path,verified,"
            + "body,created_at,edited_at,like_count,reply_count,views,liked_by_me,parent_id,"
            + "media_path,media_type,audience,community_id,repost_of,orig_id,orig_username,"
            + "orig_avatar,orig_verified,orig_body,orig_media_path,orig_media_type,"
            + "orig_created_at,repost_count,reposted_by_me,has_poll";
    static final String PFIELDS = "id,username,display_name,bio,avatar_path,cover_path,location,"
            + "website,accent,pronouns,links,birthday,is_private,verified,pinned_post_id,"
            + "created_at,last_seen,followers,following,posts,total_views,likes_received,"
            + "i_follow,follow_pending";

    // ---------- session ----------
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
        SharedPreferences.Editor e = prefs.edit();
        e.putString("at", null).putString("rt", null).putString("un", null)
                .putString("uid", null);
        e.commit();
    }

    // ---------- small helpers ----------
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

    static String clean(String q) {
        return q.toLowerCase().replaceAll("[^a-z0-9_]", "");
    }

    // ---------- accounts ----------
    private static void readSession(Http.Resp r, String fallbackName, boolean fetchName)
            throws Exception {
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
        if (fetchName && userId != null) {
            try {
                JSONArray a = getArray("/rest/v1/profiles?select=username&id=eq." + userId);
                if (a.length() > 0) {
                    username = a.getJSONObject(0).getString("username");
                }
            } catch (Exception ignore) {
            }
        }
        save();
    }

    static void signUp(String name, String password, String email) throws Exception {
        JSONObject b = new JSONObject();
        b.put("action", "signup");
        b.put("username", name);
        b.put("password", password);
        b.put("email", email);
        Http.Resp r = Http.request("POST", "/functions/v1/chirp-auth", null, b.toString(), null);
        readSession(r, name, false);
    }

    static void signIn(String id, String password) throws Exception {
        Http.Resp r = loginCall(id, password);
        readSession(r, id, true);
    }

    private static Http.Resp loginCall(String id, String password) throws Exception {
        JSONObject b = new JSONObject();
        b.put("action", "login");
        b.put("id", id);
        b.put("password", password);
        return Http.request("POST", "/functions/v1/chirp-auth", null, b.toString(), null);
    }

    static void verifyPassword(String password) throws Exception {
        Http.Resp r = loginCall(username, password);
        if (r.status != 200) {
            throw new Exception("That password is not correct.");
        }
    }

    private static long expiry(String jwt) {
        try {
            String[] parts = jwt.split("\\.");
            byte[] d = android.util.Base64.decode(parts[1], android.util.Base64.URL_SAFE);
            return new JSONObject(new String(d, "UTF-8")).optLong("exp", 0L);
        } catch (Exception e) {
            return 0L;
        }
    }

    // Refresh the login a little before it runs out, so you stay logged in.
    private static void ensureFresh() {
        if (accessToken == null || refreshToken == null) {
            return;
        }
        long now = System.currentTimeMillis() / 1000L;
        long exp = expiry(accessToken);
        if (exp == 0L || exp - now > 90L || now - lastFresh < 60L) {
            return;
        }
        lastFresh = now;
        try {
            Http.Resp rr = Http.request("POST", "/auth/v1/token?grant_type=refresh_token", null,
                    "{\"refresh_token\":\"" + refreshToken + "\"}", null);
            if (rr.status == 200) {
                readSession(rr, username, false);
            }
        } catch (Exception ignore) {
        }
    }

    static Http.Resp authedRaw(String method, String path, byte[] payload, String ctype,
            String extra, boolean binary) throws Exception {
        if (accessToken == null) {
            throw new Exception("SESSION_EXPIRED");
        }
        ensureFresh();
        Http.Resp r = Http.raw(method, path, accessToken, payload, ctype, extra, binary);
        if (r.status == 401 && refreshToken != null) {
            Http.Resp rr = Http.request("POST", "/auth/v1/token?grant_type=refresh_token", null,
                    "{\"refresh_token\":\"" + refreshToken + "\"}", null);
            if (rr.status == 200) {
                readSession(rr, username, false);
                r = Http.raw(method, path, accessToken, payload, ctype, extra, binary);
            } else {
                logout();
                throw new Exception("SESSION_EXPIRED");
            }
        }
        return r;
    }

    static Http.Resp authed(String method, String path, String json, String extra)
            throws Exception {
        byte[] p = json == null ? null : json.getBytes("UTF-8");
        return authedRaw(method, path, p, "application/json", extra, false);
    }

    static JSONArray getArray(String path) throws Exception {
        Http.Resp r = authed("GET", path, null, null);
        if (r.status != 200) {
            throw new Exception(errText(r));
        }
        return new JSONArray(r.body);
    }

    static String myId() throws Exception {
        if (userId == null) {
            Http.Resp r = authed("GET", "/auth/v1/user", null, null);
            check(r);
            userId = new JSONObject(r.body).getString("id");
            save();
        }
        return userId;
    }

    static String contactEmail() throws Exception {
        Http.Resp r = authed("GET", "/auth/v1/user", null, null);
        check(r);
        JSONObject m = new JSONObject(r.body).optJSONObject("user_metadata");
        if (m == null || m.isNull("contact_email")) {
            return "";
        }
        return m.optString("contact_email", "");
    }

    static void setContactEmail(String email) throws Exception {
        JSONObject data = new JSONObject();
        data.put("contact_email", email);
        JSONObject b = new JSONObject();
        b.put("data", data);
        check(authed("PUT", "/auth/v1/user", b.toString(), null));
    }

    static void changePassword(String oldPw, String newPw) throws Exception {
        verifyPassword(oldPw);
        JSONObject b = new JSONObject();
        b.put("password", newPw);
        check(authed("PUT", "/auth/v1/user", b.toString(), null));
    }

    static void renameUser(String newName) throws Exception {
        JSONObject o = new JSONObject();
        o.put("username", newName);
        check(authed("PATCH", "/rest/v1/profiles?id=eq." + myId(), o.toString(), MIN));
        try {
            JSONObject data = new JSONObject();
            data.put("username", newName);
            JSONObject b = new JSONObject();
            b.put("data", data);
            authed("PUT", "/auth/v1/user", b.toString(), null);
        } catch (Exception ignore) {
        }
        username = newName;
        save();
    }

    static void deleteAccount(String password) throws Exception {
        verifyPassword(password);
        check(authed("POST", "/rest/v1/rpc/delete_my_account", "{}", null));
        logout();
    }

    // ---------- posts ----------
    static JSONArray feed(String view, String filter, int limit, int offset) throws Exception {
        return getArray("/rest/v1/" + view + "?select=" + FIELDS + "&" + filter
                + "&limit=" + limit + "&offset=" + offset);
    }

    static void post(String text, long parentId, String mediaPath, String mediaType)
            throws Exception {
        postFull(text, parentId, mediaPath, mediaType, null, null);
    }

    static void postFull(String text, long parentId, String mediaPath, String mediaType,
            Long communityId, Long repostOf) throws Exception {
        JSONObject o = new JSONObject();
        o.put("body", text == null ? "" : text);
        if (parentId > 0) {
            o.put("parent_id", parentId);
        }
        if (mediaPath != null) {
            o.put("media_path", mediaPath);
            o.put("media_type", mediaType);
        }
        if (communityId != null && communityId.longValue() > 0) {
            o.put("community_id", communityId.longValue());
        }
        if (repostOf != null && repostOf.longValue() > 0) {
            o.put("repost_of", repostOf.longValue());
        }
        check(authed("POST", "/rest/v1/posts", o.toString(), MIN));
    }

    static void editPost(long id, String text) throws Exception {
        JSONObject o = new JSONObject();
        o.put("body", text);
        Http.Resp r = authed("PATCH", "/rest/v1/posts?id=eq." + id, o.toString(),
                "Prefer: return=representation");
        check(r);
        if (new JSONArray(r.body).length() == 0) {
            throw new Exception("Posts can only be edited for 15 minutes after posting.");
        }
    }

    static void pinPost(Long id) throws Exception {
        JSONObject o = new JSONObject();
        o.put("pinned_post_id", id == null ? JSONObject.NULL : id);
        check(authed("PATCH", "/rest/v1/profiles?id=eq." + myId(), o.toString(), MIN));
    }

    static void recordView(long id) throws Exception {
        JSONObject o = new JSONObject();
        o.put("post_id", id);
        authed("POST", "/rest/v1/rpc/increment_post_views", o.toString(), null);
    }

    static JSONObject getPost(long id) throws Exception {
        JSONArray a = getArray("/rest/v1/post_feed?select=" + FIELDS + "&id=eq." + id);
        return a.length() > 0 ? a.getJSONObject(0) : null;
    }

    static void deletePost(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/posts?id=eq." + id, null, MIN));
    }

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

    // ---------- reposts (0.9) ----------
    static void repost(long id) throws Exception {
        JSONObject o = new JSONObject();
        o.put("repost_of", id);
        o.put("body", "");
        Http.Resp r = authed("POST", "/rest/v1/posts", o.toString(), MIN);
        if (r.status != 409 && r.status != 23505) {
            check(r);
        }
    }

    static void unrepost(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/posts?repost_of=eq." + id + "&author_id=eq."
                + myId() + "&body=eq.", null, MIN));
    }

    // ---------- bookmarks (0.9) ----------
    static boolean isBookmarked(long postId) throws Exception {
        JSONArray a = getArray("/rest/v1/bookmarks?select=post_id&post_id=eq." + postId
                + "&user_id=eq." + myId());
        return a.length() > 0;
    }

    static void bookmark(long postId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("post_id", postId);
        Http.Resp r = authed("POST", "/rest/v1/bookmarks", o.toString(), MIN);
        if (r.status != 409) {
            check(r);
        }
    }

    static void unbookmark(long postId) throws Exception {
        check(authed("DELETE", "/rest/v1/bookmarks?post_id=eq." + postId + "&user_id=eq."
                + myId(), null, MIN));
    }

    static ArrayList<JSONObject> bookmarkPosts() throws Exception {
        JSONArray ids = getArray("/rest/v1/bookmarks?select=post_id&user_id=eq." + myId()
                + "&order=created_at.desc&limit=60");
        ArrayList<Long> order = new ArrayList<Long>();
        StringBuffer in = new StringBuffer();
        for (int i = 0; i < ids.length(); i++) {
            long id = ids.getJSONObject(i).getLong("post_id");
            order.add(Long.valueOf(id));
            if (i > 0) {
                in.append(",");
            }
            in.append(id);
        }
        ArrayList<JSONObject> out = new ArrayList<JSONObject>();
        if (order.size() == 0) {
            return out;
        }
        JSONArray a = getArray("/rest/v1/post_feed?select=" + FIELDS + "&id=in.(" + in
                + ")&limit=60");
        for (int k = 0; k < order.size(); k++) {
            long want = order.get(k).longValue();
            for (int j = 0; j < a.length(); j++) {
                JSONObject o = a.getJSONObject(j);
                if (o.optLong("id") == want) {
                    out.add(o);
                    break;
                }
            }
        }
        return out;
    }

    // ---------- polls (0.9) ----------
    static long createPoll(String body, ArrayList<String> options) throws Exception {
        JSONObject o = new JSONObject();
        o.put("p_body", body);
        JSONArray arr = new JSONArray();
        for (int i = 0; i < options.size(); i++) {
            arr.put(options.get(i));
        }
        o.put("p_options", arr);
        o.put("p_audience", "everyone");
        Http.Resp r = authed("POST", "/rest/v1/rpc/create_poll_post", o.toString(), null);
        check(r);
        return Long.parseLong(r.body.trim());
    }

    static JSONArray pollOptions(long postId) throws Exception {
        return getArray("/rest/v1/poll_view?select=id,post_id,position,text,votes,mine"
                + "&post_id=eq." + postId + "&order=position.asc");
    }

    static void votePoll(long postId, long optionId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("post_id", postId);
        o.put("option_id", optionId);
        Http.Resp r = authed("POST", "/rest/v1/poll_votes", o.toString(), MIN);
        if (r.status != 409) {
            check(r);
        }
    }

    // ---------- messages (0.9) ----------
    static JSONArray conversations() throws Exception {
        return getArray("/rest/v1/conversation_list?select=other_id,username,avatar_path,"
                + "verified,last_body,last_at,last_from_me,unread&order=last_at.desc&limit=100");
    }

    static JSONArray messagesWith(String otherId) throws Exception {
        String me = myId();
        return getArray("/rest/v1/messages?select=id,sender_id,recipient_id,body,created_at,"
                + "read_at&or=(and(sender_id.eq." + me + ",recipient_id.eq." + otherId
                + "),and(sender_id.eq." + otherId + ",recipient_id.eq." + me
                + "))&order=created_at.asc&limit=100");
    }

    static void sendMessage(String recipientId, String body) throws Exception {
        JSONObject o = new JSONObject();
        o.put("recipient_id", recipientId);
        o.put("body", body);
        check(authed("POST", "/rest/v1/messages", o.toString(), MIN));
    }

    static void deleteMessage(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/messages?id=eq." + id, null, MIN));
    }

    static void markConversationRead(String otherId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("p_other", otherId);
        authed("POST", "/rest/v1/rpc/mark_conversation_read", o.toString(), null);
    }

    /** Returns {unread messages, unread notifications}. */
    static int[] unreadCounts() throws Exception {
        int[] out = { 0, 0 };
        Http.Resp r = authed("POST", "/rest/v1/rpc/unread_counts", "{}", null);
        if (r.status == 200) {
            try {
                JSONArray a = new JSONArray(r.body);
                if (a.length() > 0) {
                    JSONObject o = a.getJSONObject(0);
                    out[0] = o.optInt("messages", 0);
                    out[1] = o.optInt("notifications", 0);
                }
            } catch (Exception ignore) {
            }
        }
        return out;
    }

    // ---------- notifications (0.9) ----------
    static JSONArray notifications() throws Exception {
        return getArray("/rest/v1/notification_list?select=id,kind,post_id,created_at,"
                + "read_at,actor_id,actor_username,actor_avatar,actor_verified,post_snippet"
                + "&order=created_at.desc&limit=60");
    }

    static void markNotificationsRead() throws Exception {
        authed("POST", "/rest/v1/rpc/mark_notifications_read", "{}", null);
    }

    static void deleteNotification(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/notifications?id=eq." + id, null, MIN));
    }

    // ---------- people ----------
    private static ArrayList<String> names(JSONArray a) throws Exception {
        ArrayList<String> out = new ArrayList<String>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.getJSONObject(i).optJSONObject("profiles");
            if (p != null && p.has("username")) {
                out.add(p.getString("username"));
            }
        }
        return out;
    }

    static ArrayList<String> likedBy(long postId) throws Exception {
        return names(getArray("/rest/v1/likes?select=profiles(username)&post_id=eq." + postId
                + "&order=created_at.desc&limit=100"));
    }

    static ArrayList<String> followersOf(String profileId) throws Exception {
        return names(getArray("/rest/v1/follows?select=profiles!follower_id(username)"
                + "&followee_id=eq." + profileId
                + "&status=eq.accepted&order=created_at.desc&limit=100"));
    }

    static ArrayList<String> followingOf(String profileId) throws Exception {
        return names(getArray("/rest/v1/follows?select=profiles!followee_id(username)"
                + "&follower_id=eq." + profileId
                + "&status=eq.accepted&order=created_at.desc&limit=100"));
    }

    static JSONObject profile(String name) throws Exception {
        JSONArray a = getArray("/rest/v1/profile_stats?select=" + PFIELDS + "&username=eq." + name);
        return a.length() > 0 ? a.getJSONObject(0) : null;
    }

    static JSONArray search(String q) throws Exception {
        String c = clean(q);
        return getArray("/rest/v1/profile_stats?select=" + PFIELDS
                + "&or=(username.ilike.*" + c + "*,display_name.ilike.*" + c + "*)"
                + "&order=followers.desc,username.asc&limit=25");
    }

    static JSONArray suggestions() throws Exception {
        Http.Resp r = authed("POST", "/rest/v1/rpc/suggested_people", "{}", null);
        if (r.status != 200) {
            throw new Exception(errText(r));
        }
        return new JSONArray(r.body);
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

    static void updateProfile(String displayName, String bio, String location, String website,
            String accent) throws Exception {
        updateProfileFull(displayName, bio, location, website, accent, "", "", "", false, true);
    }

    static void updateProfileFull(String displayName, String bio, String location, String website,
            String accent, String pronouns, String links, String birthday, boolean isPrivate,
            boolean showLastSeen) throws Exception {
        JSONObject o = new JSONObject();
        o.put("display_name", displayName == null ? "" : displayName);
        o.put("bio", bio == null ? "" : bio);
        o.put("location", location == null ? "" : location);
        o.put("website", website == null ? "" : website);
        o.put("accent", accent);
        o.put("pronouns", emptyToNull(pronouns));
        o.put("links", emptyToNull(links));
        o.put("birthday", emptyToNull(birthday));
        o.put("is_private", isPrivate);
        o.put("show_last_seen", showLastSeen);
        check(authed("PATCH", "/rest/v1/profiles?id=eq." + myId(), o.toString(), MIN));
    }

    private static Object emptyToNull(String s) {
        if (s == null || s.trim().length() == 0) {
            return JSONObject.NULL;
        }
        return s.trim();
    }

    // ---------- presence and follows-you (1.0) ----------
    static JSONObject presence(String profileId) throws Exception {
        JSONArray a = getArray("/rest/v1/profiles?select=last_seen,show_last_seen&id=eq."
                + profileId);
        return a.length() > 0 ? a.getJSONObject(0) : new JSONObject();
    }

    static boolean followsMe(String profileId) throws Exception {
        JSONArray a = getArray("/rest/v1/follows?select=follower_id&follower_id=eq."
                + profileId + "&followee_id=eq." + myId() + "&status=eq.accepted&limit=1");
        return a.length() > 0;
    }

    static void setCover(String path) throws Exception {
        JSONObject o = new JSONObject();
        o.put("cover_path", path == null ? JSONObject.NULL : path);
        check(authed("PATCH", "/rest/v1/profiles?id=eq." + myId(), o.toString(), MIN));
    }

    static void touchLastSeen() {
        try {
            authed("POST", "/rest/v1/rpc/touch_last_seen", "{}", null);
        } catch (Exception ignore) {
        }
    }

    static boolean isAdmin() throws Exception {
        JSONArray a = getArray("/rest/v1/profiles?select=is_admin&id=eq." + myId());
        return a.length() > 0 && a.getJSONObject(0).optBoolean("is_admin", false);
    }

    // ---------- follow requests (0.9) ----------
    static JSONArray followRequests() throws Exception {
        return getArray("/rest/v1/follows?select=follower_id,created_at,"
                + "profiles!follower_id(username,display_name,avatar_path,verified)"
                + "&followee_id=eq." + myId()
                + "&status=eq.pending&order=created_at.desc&limit=100");
    }

    static void acceptFollow(String followerId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("status", "accepted");
        check(authed("PATCH", "/rest/v1/follows?follower_id=eq." + followerId
                + "&followee_id=eq." + myId(), o.toString(), MIN));
    }

    static void denyFollow(String followerId) throws Exception {
        check(authed("DELETE", "/rest/v1/follows?follower_id=eq." + followerId
                + "&followee_id=eq." + myId(), null, MIN));
    }

    static ArrayList<String> mutuals(String profileId) throws Exception {
        ArrayList<String> out = new ArrayList<String>();
        JSONObject o = new JSONObject();
        o.put("p_profile", profileId);
        Http.Resp r = authed("POST", "/rest/v1/rpc/mutual_followers", o.toString(), null);
        if (r.status == 200) {
            JSONArray a = new JSONArray(r.body);
            for (int i = 0; i < a.length(); i++) {
                out.add(a.getJSONObject(i).getString("username"));
            }
        }
        return out;
    }

    // ---------- search posts and hashtags (0.9) ----------
    static JSONArray searchPosts(String q) throws Exception {
        String[] parts = q.toLowerCase().split("[^a-z0-9_#]+");
        String filter = "";
        int n = 0;
        for (int i = 0; i < parts.length && n < 4; i++) {
            String p = parts[i].replaceAll("[^a-z0-9_#]", "");
            if (p.length() == 0) {
                continue;
            }
            p = p.replace("#", "%23");
            filter += "&body=ilike.*" + p + "*";
            n++;
        }
        if (n == 0) {
            return new JSONArray();
        }
        return getArray("/rest/v1/post_feed?select=" + FIELDS
                + "&parent_id=is.null" + filter + "&order=created_at.desc&limit=30");
    }

    static JSONArray hashtagPosts(String tag) throws Exception {
        String c = clean(tag);
        return getArray("/rest/v1/post_feed?select=" + FIELDS
                + "&parent_id=is.null&body=ilike.*%23" + c
                + "*&order=created_at.desc&limit=50");
    }

    static JSONArray recentPosts(int limit) throws Exception {
        return getArray("/rest/v1/post_feed?select=id,body,created_at&parent_id=is.null"
                + "&order=created_at.desc&limit=" + limit);
    }

    // ---------- reports and admin (0.9) ----------
    static void report(String reason, Long postId, String userId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("reason", reason);
        if (postId != null) {
            o.put("post_id", postId.longValue());
        }
        if (userId != null) {
            o.put("user_id", userId);
        }
        check(authed("POST", "/rest/v1/reports", o.toString(), MIN));
    }

    static JSONArray adminReports() throws Exception {
        return getArray("/rest/v1/report_list?select=id,post_id,user_id,reason,handled,"
                + "created_at,reporter_username,target_username,post_snippet,post_author"
                + "&handled=eq.false&order=created_at.desc&limit=60");
    }

    static void handleReport(long id) throws Exception {
        JSONObject o = new JSONObject();
        o.put("handled", true);
        check(authed("PATCH", "/rest/v1/reports?id=eq." + id, o.toString(), MIN));
    }

    static void adminDeletePost(long id) throws Exception {
        JSONObject o = new JSONObject();
        o.put("p_id", id);
        check(authed("POST", "/rest/v1/rpc/admin_delete_post", o.toString(), null));
    }

    static void adminSetBanned(String userId, boolean banned) throws Exception {
        JSONObject o = new JSONObject();
        o.put("p_user", userId);
        o.put("p_banned", banned);
        check(authed("POST", "/rest/v1/rpc/admin_set_banned", o.toString(), null));
    }

    // ---------- lists (0.9) ----------
    static JSONArray myLists() throws Exception {
        return getArray("/rest/v1/lists?select=id,name,created_at&owner_id=eq." + myId()
                + "&order=created_at.desc");
    }

    static long createList(String name) throws Exception {
        JSONObject o = new JSONObject();
        o.put("name", name);
        Http.Resp r = authed("POST", "/rest/v1/lists", o.toString(),
                "Prefer: return=representation");
        check(r);
        return new JSONArray(r.body).getJSONObject(0).getLong("id");
    }

    static void deleteList(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/lists?id=eq." + id, null, MIN));
    }

    static JSONArray listMembers(long listId) throws Exception {
        return getArray("/rest/v1/list_members?select=user_id,"
                + "profiles!user_id(username,display_name,avatar_path)&list_id=eq." + listId
                + "&limit=100");
    }

    static void addToList(long listId, String userId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("list_id", listId);
        o.put("user_id", userId);
        Http.Resp r = authed("POST", "/rest/v1/list_members", o.toString(), MIN);
        if (r.status != 409) {
            check(r);
        }
    }

    static void removeFromList(long listId, String userId) throws Exception {
        check(authed("DELETE", "/rest/v1/list_members?list_id=eq." + listId
                + "&user_id=eq." + userId, null, MIN));
    }

    static ArrayList<String> listMemberIds(long listId) throws Exception {
        JSONArray a = listMembers(listId);
        ArrayList<String> out = new ArrayList<String>();
        for (int i = 0; i < a.length(); i++) {
            out.add(a.getJSONObject(i).getString("user_id"));
        }
        return out;
    }

    static JSONArray postsByIds(ArrayList<String> ids, int limit, int offset) throws Exception {
        if (ids.size() == 0) {
            return new JSONArray();
        }
        StringBuffer in = new StringBuffer();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                in.append(",");
            }
            in.append(ids.get(i));
        }
        return getArray("/rest/v1/post_feed?select=" + FIELDS
                + "&parent_id=is.null&author_id=in.(" + in
                + ")&order=created_at.desc&limit=" + limit + "&offset=" + offset);
    }

    // ---------- communities (0.9) ----------
    static JSONArray communities() throws Exception {
        JSONArray a = getArray("/rest/v1/communities?select=id,name,description,created_by,"
                + "created_at&order=name.asc&limit=100");
        JSONArray m = getArray("/rest/v1/community_members?select=community_id&limit=1000");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            long id = o.optLong("id");
            int n = 0;
            for (int j = 0; j < m.length(); j++) {
                if (m.getJSONObject(j).optLong("community_id") == id) {
                    n++;
                }
            }
            o.put("member_count", n);
        }
        return a;
    }

    static ArrayList<Long> myCommunityIds() throws Exception {
        JSONArray a = getArray("/rest/v1/community_members?select=community_id&user_id=eq."
                + myId() + "&limit=100");
        ArrayList<Long> out = new ArrayList<Long>();
        for (int i = 0; i < a.length(); i++) {
            out.add(Long.valueOf(a.getJSONObject(i).getLong("community_id")));
        }
        return out;
    }

    static long createCommunity(String name, String description) throws Exception {
        JSONObject o = new JSONObject();
        o.put("name", name);
        o.put("description", description);
        o.put("created_by", myId());
        Http.Resp r = authed("POST", "/rest/v1/communities", o.toString(),
                "Prefer: return=representation");
        check(r);
        return new JSONArray(r.body).getJSONObject(0).getLong("id");
    }

    static void deleteCommunity(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/communities?id=eq." + id, null, MIN));
    }

    static void joinCommunity(long id) throws Exception {
        JSONObject o = new JSONObject();
        o.put("community_id", id);
        Http.Resp r = authed("POST", "/rest/v1/community_members", o.toString(), MIN);
        if (r.status != 409) {
            check(r);
        }
    }

    static void leaveCommunity(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/community_members?community_id=eq." + id
                + "&user_id=eq." + myId(), null, MIN));
    }

    static JSONArray communityFeed(long id) throws Exception {
        return getArray("/rest/v1/post_feed?select=" + FIELDS
                + "&parent_id=is.null&community_id=eq." + id
                + "&order=created_at.desc&limit=30");
    }

    static JSONArray communityMembers(long id) throws Exception {
        return getArray("/rest/v1/community_members?select=user_id,"
                + "profiles!user_id(username,display_name,avatar_path)&community_id=eq." + id
                + "&limit=100");
    }

    // ---------- gallery (0.9) ----------
    static JSONArray mediaOf(String profileId, int limit) throws Exception {
        return getArray("/rest/v1/post_feed?select=id,media_path,media_type,body,created_at"
                + "&author_id=eq." + profileId + "&media_path=not.is.null"
                + "&media_type=in.(photo,video)&order=created_at.desc&limit=" + limit);
    }

    // ---------- pictures and videos ----------
    static String thumbPath(String fullPath) {
        if (fullPath.endsWith(".jpg")) {
            return fullPath.substring(0, fullPath.length() - 4) + "_t.jpg";
        }
        return fullPath;
    }

    static String upload(byte[] data, String ext, String mime) throws Exception {
        String path = myId() + "/" + System.currentTimeMillis() + "." + ext;
        check(authedRaw("POST", "/storage/v1/object/" + BUCKET + "/" + path, data, mime,
                null, false));
        return path;
    }

    /** Uploads a small preview and the full photo. Returns the full photo's path. */
    static String uploadPhoto(byte[] full, byte[] thumb) throws Exception {
        String base = myId() + "/" + System.currentTimeMillis();
        check(authedRaw("POST", "/storage/v1/object/" + BUCKET + "/" + base + "_t.jpg", thumb,
                "image/jpeg", null, false));
        check(authedRaw("POST", "/storage/v1/object/" + BUCKET + "/" + base + ".jpg", full,
                "image/jpeg", null, false));
        return base + ".jpg";
    }

    /** Voice notes (.amr). Tries audio/amr first, then a type the bucket already allows. */
    static String uploadAudio(byte[] data) throws Exception {
        String path = myId() + "/" + System.currentTimeMillis() + ".amr";
        Http.Resp r = authedRaw("POST", "/storage/v1/object/" + BUCKET + "/" + path, data,
                "audio/amr", null, false);
        if (r.status < 200 || r.status >= 300) {
            r = authedRaw("POST", "/storage/v1/object/" + BUCKET + "/" + path, data,
                    "video/3gpp", null, false);
            if (r.status < 200 || r.status >= 300) {
                throw new Exception(errText(r));
            }
        }
        return path;
    }

    static byte[] download(String objectPath) throws Exception {
        Http.Resp r = Http.raw("GET", "/storage/v1/object/public/" + BUCKET + "/" + objectPath,
                null, null, null, null, true);
        if (r.status != 200) {
            throw new Exception("Could not load the file (HTTP " + r.status + ")");
        }
        return r.data;
    }

    static void setAvatar(String path) throws Exception {
        JSONObject o = new JSONObject();
        o.put("avatar_path", path == null ? JSONObject.NULL : path);
        check(authed("PATCH", "/rest/v1/profiles?id=eq." + myId(), o.toString(), MIN));
    }

    // ---------- update check ----------
    /** Returns {latestCode, latestName, notes}. */
    static String[] latestVersion() throws Exception {
        Http.Resp r = Http.request("GET", "/rest/v1/app_info?select=key,value", null, null, null);
        if (r.status != 200) {
            throw new Exception(errText(r));
        }
        JSONArray a = new JSONArray(r.body);
        String[] out = { "0", "", "" };
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            String k = o.getString("key");
            if (k.equals("latest_version_code")) {
                out[0] = o.getString("value");
            } else if (k.equals("latest_version_name")) {
                out[1] = o.getString("value");
            } else if (k.equals("notes")) {
                out[2] = o.getString("value");
            }
        }
        return out;
    }
}
