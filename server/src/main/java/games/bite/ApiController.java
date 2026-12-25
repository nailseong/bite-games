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
    /** 게임 id → 화면에 보이는 이름. 게임을 추가하면 여기에도 넣는다. 뺀 게임은 여기서 지우면 현황에서도 사라진다(기록은 남음). */
    static final Map<String, String> GAMES = Map.ofEntries(
            Map.entry("half", "반띵"),
            Map.entry("jelly", "젤리 뭉치기"),
            Map.entry("seal", "물개 균형"),
            Map.entry("pour", "딱 거기까지"),
            Map.entry("time", "마음속 초시계"),
            Map.entry("round", "동그라미"),
            Map.entry("croc", "악어 아~"),
            Map.entry("count", "몇 마리게"),
            Map.entry("noodle", "국수 뽑기"),
            Map.entry("burger", "버거 쌓기"),
            Map.entry("cham", "카멜레온"),
            Map.entry("worm", "애벌레 한 붓"),
            Map.entry("odd", "딴 녀석 찾기"),
            Map.entry("frog", "개구리 합창"),
            Map.entry("coin", "동전 지갑"),
            Map.entry("mirror", "나비 날개"),
            Map.entry("land", "달 착륙"),
            Map.entry("puff", "풍선 배짱"),
            Map.entry("mugung", "무궁화 꽃"),
            Map.entry("pair", "짝꿍 찾기"),
            Map.entry("wire", "구불구불 길"),
            Map.entry("spin", "돌려 맞추기"),
            Map.entry("size", "작은 순서"),
            Map.entry("gone", "누가 사라졌게"),
            Map.entry("pipe", "물길 잇기"),
            Map.entry("park", "칼주차"),
            Map.entry("mix", "물감 섞기"),
            Map.entry("dodge", "우주 산책"),
            Map.entry("cups", "야바위"),
            Map.entry("heavy", "누가 무겁게"),
            Map.entry("stars", "별자리 잇기"),
            Map.entry("fit", "빈칸 조각"),
            Map.entry("sort", "착착 분류"));
    private static final Set<String> MODES = Set.of("run", "pick");
    private static final Set<String> SCREENS = Set.of("score", "final");
    private static final Pattern TWIST = Pattern.compile("[a-z0-9]{0,16}");
    private static final Pattern PLAYER = Pattern.compile("[0-9a-f-]{36}");

    private static final Set<String> JELLY_MODES = Set.of("run", "day");
    private static final Set<String> JELLY_KINDS = Set.of("start", "clear");
    private static final Pattern DAY = Pattern.compile("20[0-9]{2}-[01][0-9]-[0-3][0-9]");

    private final ScoreStore store;
    private final JellyStore jelly;

    public ApiController(ScoreStore store, JellyStore jelly) {
        this.store = store;
        this.jelly = jelly;
    }

    /** rid와 idx는 이 플레이가 속한 도전과 그 안의 순서(1부터). 예전 화면은 보내지 않는다 */
    public record Play(String player, Integer ver, String game, Integer score, String mode, String rid, Integer idx) {}

    /** 도전 시작. pick이면 고른 게임, run이면 game은 빈 문자열 */
    public record Session(String player, String rid, String mode, String game) {}

    public record Run(String player, Integer ver, Integer total) {}

    public record Love(String player, String game, Boolean on) {}

    /**
     * 플레이 하나에 누른 평가. rate는 1 좋아요, -1 싫어요, 0 취소. src는 누른 화면(score: 점수 팝업, final: 마지막 화면).
     * on은 싫어요가 없던 화면이 rate 대신 보낸다.
     */
    public record Like(String player, String pid, Integer ver, String game, Integer score, String mode, String twist,
                       String src, Integer rate, Boolean on) {

        int value() {
            return rate != null ? rate : on ? 1 : 0;
        }
    }

    public record Share(String player, Integer total) {}

    /** 젤리 뭉치기. run은 무한 모드(stage는 1부터), day는 일일 도전(day가 날짜, stage는 0). */
    public record Jelly(String player, String mode, Integer stage, String day, String kind, Integer par, Integer hints,
                        Integer retries, Integer undos, Integer secs) {}

    @GetMapping("/health")
    public Map<String, Object> health() {
        // api는 화면이 쓰는 기능이 늘 때 올린다. 맥미니가 갱신됐는지 밖에서 확인할 때 본다.
        return Map.of("ok", true, "api", 5);
    }

    @PostMapping("/plays")
    public ScoreStore.Rank play(@RequestBody Play p) {
        check(player(p.player()) && between(p.ver(), 1, 1000) && game(p.game()) && between(p.score(), 0, 100)
                && p.mode() != null && MODES.contains(p.mode())
                && (p.rid() == null ? p.idx() == null : player(p.rid()) && between(p.idx(), 1, 10)));
        return store.addPlay(p.ver(), p.player(), p.game(), p.score(), p.mode(), p.rid(), p.idx());
    }

    @PostMapping("/sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void session(@RequestBody Session s) {
        check(player(s.player()) && player(s.rid()) && s.mode() != null && MODES.contains(s.mode()) && s.game() != null
                && ("pick".equals(s.mode()) ? game(s.game()) : s.game().isEmpty()));
        store.addSession(s.rid(), s.player(), s.mode(), s.game());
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

    @PostMapping("/likes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void like(@RequestBody Like l) {
        check(player(l.player()) && player(l.pid()) && between(l.ver(), 1, 1000) && game(l.game())
                && between(l.score(), 0, 100) && l.mode() != null && MODES.contains(l.mode())
                && l.twist() != null && TWIST.matcher(l.twist()).matches()
                && l.src() != null && SCREENS.contains(l.src())
                && (l.rate() == null ? l.on() != null : between(l.rate(), -1, 1)));
        store.setLike(l);
    }

    @PostMapping("/shares")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void share(@RequestBody Share s) {
        check(player(s.player()) && between(s.total(), 0, 1000));
        store.addShare(s.player(), s.total());
    }

    @PostMapping("/jelly")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void jelly(@RequestBody Jelly j) {
        boolean run = "run".equals(j.mode());
        check(player(j.player()) && j.mode() != null && JELLY_MODES.contains(j.mode())
                && j.kind() != null && JELLY_KINDS.contains(j.kind()) && j.day() != null
                && (run ? between(j.stage(), 1, 1_000_000) && j.day().isEmpty()
                        : between(j.stage(), 0, 0) && DAY.matcher(j.day()).matches())
                && between(j.par(), 1, 30) && between(j.hints(), 0, 999) && between(j.retries(), 0, 999)
                && between(j.undos(), 0, 9999) && between(j.secs(), 0, 86_400));
        jelly.add(j);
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
        return v != null && GAMES.containsKey(v);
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
