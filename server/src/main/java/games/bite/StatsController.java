package games.bite;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 현황을 JSON으로. 밖에서도 열리지만 열쇠가 맞을 때만 답하고, 틀리면 없는 주소처럼 군다. */
@RestController
public class StatsController {

    private final ScoreStore store;
    private final JellyStore jelly;
    private final byte[] keyHash;

    public StatsController(ScoreStore store, JellyStore jelly, @Value("${bite.stats-key-sha256:}") String keyHash) {
        this.store = store;
        this.jelly = jelly;
        this.keyHash = keyHash.isBlank() ? null : HexFormat.of().parseHex(keyHash);
    }

    @GetMapping("/api/stats")
    public Map<String, Object> stats(@RequestParam(defaultValue = "") String key) throws Exception {
        byte[] got = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
        if (keyHash == null || !MessageDigest.isEqual(keyHash, got)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        Map<String, Object> bite = new LinkedHashMap<>();
        bite.put("summary", store.summary());
        bite.put("games", store.games());
        bite.put("byVersion", store.gamesByVersion());
        bite.put("daily", store.daily());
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
