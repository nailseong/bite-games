package games.bite;

import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "${bite.origin}", maxAge = 86400)
public class ApiController {

    /** 게임을 추가하면 여기에도 id를 추가한다. */
    static final Set<String> GAMES = Set.of(
            "half", "jelly", "seal", "pour", "time", "round", "croc", "count", "noodle", "burger", "cham", "worm",
            "odd", "frog", "coin", "mirror", "land", "puff", "mugung", "pair", "wire", "spin", "size", "gone",
            "lamp", "pipe", "park", "mix", "shadow", "dodge", "ladder", "cups", "heavy", "stars", "fit", "sort");
    private static final Set<String> MODES = Set.of("run", "pick");
    private static final Pattern PLAYER = Pattern.compile("[0-9a-f-]{36}");

    private final ScoreStore store;

    public ApiController(ScoreStore store) {
        this.store = store;
    }

    public record Play(String player, Integer ver, String game, Integer score, String mode) {}

    public record Run(String player, Integer ver, Integer total) {}

    public record Love(String player, String game, Boolean on) {}

    public record Share(String player, Integer total) {}

    @GetMapping("/health")
    public Map<String, Boolean> health() {
        return Map.of("ok", true);
    }

    @PostMapping("/plays")
    public ScoreStore.Rank play(@RequestBody Play p) {
        check(player(p.player()) && between(p.ver(), 1, 1000) && game(p.game()) && between(p.score(), 0, 100)
                && p.mode() != null && MODES.contains(p.mode()));
        return store.addPlay(p.ver(), p.player(), p.game(), p.score(), p.mode());
    }

    @PostMapping("/runs")
    public ScoreStore.Rank run(@RequestBody Run r) {
        check(player(r.player()) && between(r.ver(), 1, 1000) && between(r.total(), 0, 1000));
        return store.addRun(r.ver(), r.player(), r.total());
    }

    @PostMapping("/loves")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void love(@RequestBody Love l) {
        check(player(l.player()) && game(l.game()) && l.on() != null);
        store.setLove(l.player(), l.game(), l.on());
    }

    @PostMapping("/shares")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void share(@RequestBody Share s) {
        check(player(s.player()) && between(s.total(), 0, 1000));
        store.addShare(s.player(), s.total());
    }

    @PostMapping("/tips")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void tip(@RequestBody Share s) {
        check(player(s.player()) && between(s.total(), 0, 1000));
        store.addTip(s.player(), s.total());
    }

    private static boolean player(String v) {
        return v != null && PLAYER.matcher(v).matches();
    }

    private static boolean game(String v) {
        return v != null && GAMES.contains(v);
    }

    private static boolean between(Integer v, int min, int max) {
        return v != null && v >= min && v <= max;
    }

    private static void check(boolean ok) {
        if (!ok) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }
}
