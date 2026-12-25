package games.bite;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.net.URLEncoder;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 현황을 JSON으로. 밖에서도 열리지만 열쇠가 맞을 때만 답하고, 틀리면 없는 주소처럼 군다. */
@RestController
@CrossOrigin(origins = "${bite.origin}", maxAge = 86400)
public class StatsController {

    private final ScoreStore store;
    private final JellyStore jelly;
    private final byte[] keyHash;
    private final AdminController admin;

    public StatsController(ScoreStore store, JellyStore jelly, AdminController admin, @Value("${bite.stats-key-sha256:}") String keyHash) {
        this.store = store;
        this.jelly = jelly;
        this.admin = admin;
        this.keyHash = keyHash.isBlank() ? null : HexFormat.of().parseHex(keyHash);
    }

    private void check(String key) throws Exception {
        byte[] got = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
        if (keyHash == null || !MessageDigest.isEqual(keyHash, got)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    /** 현황 화면을 밖에서(폰에서) 볼 때. 열쇠가 맞아야 열린다 */
    @GetMapping(value = "/api/admin", produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
    public String page(@RequestParam(defaultValue = "") String key, @RequestParam(defaultValue = "") String tab)
            throws Exception {
        check(key);
        String k = URLEncoder.encode(key, StandardCharsets.UTF_8);
        return admin.admin(tab).replace("href=\"/admin?tab=jelly\"", "href=\"/api/admin?key=" + k + "&amp;tab=jelly\"")
                .replace("href=\"/admin\"", "href=\"/api/admin?key=" + k + "\"")
                .replace("<meta charset=\"utf-8\">", "<meta charset=\"utf-8\"><meta name=\"robots\" content=\"noindex\"><meta name=\"referrer\" content=\"no-referrer\">");
    }

    @GetMapping("/api/stats")
    public Map<String, Object> stats(@RequestParam(defaultValue = "") String key) throws Exception {
        check(key);
        Map<String, Object> bite = new LinkedHashMap<>();
        bite.put("summary", store.summary());
        bite.put("games", store.games());
        bite.put("byVersion", store.gamesByVersion());
        bite.put("daily", store.daily());
        bite.put("funnel", store.funnel());
        bite.put("runFunnel", store.runFunnel());
        bite.put("picks", store.picks());
        bite.put("oldPicks", store.oldPicks());
        bite.put("recentPlays", store.recentPlays());
        bite.put("recentLikes", store.recentLikes());
        Map<String, Object> j = new LinkedHashMap<>();
        j.put("summary", jelly.summary());
        j.put("players", jelly.players());
        j.put("spread", jelly.spread());
        j.put("stages", jelly.stages());
        j.put("days", jelly.days());
        j.put("daily", jelly.daily());
        j.put("recent", jelly.recent());
        return Map.of("bite", bite, "jelly", j);
    }
}
