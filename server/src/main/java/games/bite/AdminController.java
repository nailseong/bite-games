package games.bite;

import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 이 컴퓨터에서만 열리는 현황 화면: http://localhost:8787/admin */
@RestController
public class AdminController {

    private static final String STYLE = """
            <!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
            <style>body{font:16px/1.5 system-ui;max-width:900px;margin:32px auto;padding:0 16px;color-scheme:light dark}
            table{width:100%;border-collapse:collapse}.wrap{overflow-x:auto}
            @media(max-width:600px){body{font-size:14px;margin:16px auto}th,td{padding:5px 4px}h1{font-size:24px}}th,td{padding:6px 8px;text-align:right;border-bottom:1px solid #8884}
            th:first-child,td:first-child{text-align:left}nav{display:flex;gap:8px;margin-bottom:16px}
            nav a{padding:8px 16px;border-radius:99px;text-decoration:none;color:inherit;background:#8882}nav a.on{background:#2a1220;color:#ffd23f}
            .bar{display:inline-block;height:12px;border-radius:6px;background:#ff5c8a;vertical-align:middle}
            details{margin:12px 0}summary{cursor:pointer}</style>
            """;

    private final ScoreStore store;
    private final JellyStore jelly;

    public AdminController(ScoreStore store, JellyStore jelly) {
        this.store = store;
        this.jelly = jelly;
    }

    private static String tabs(boolean jelly) {
        return "<nav><a href=\"/admin\"%s>한입 게임</a><a href=\"/admin?tab=jelly\"%s>젤리 뭉치기</a></nav>"
                .formatted(jelly ? "" : " class=on", jelly ? " class=on" : "");
    }

    @GetMapping(value = "/admin", produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
    @SuppressWarnings("unchecked")
    public String admin(@RequestParam(defaultValue = "") String tab) {
        if (tab.equals("jelly")) {
            return jellyPage();
        }
        Map<String, Object> s = store.summary();
        StringBuilder rows = new StringBuilder();
        for (Map<String, Object> g : store.games()) {
            rows.append("<tr><td>%s<td>%s<td>%s<td>%s<td>%s<td>%s<td>%s<td>%s<td>%s%%".formatted(
                    name(g), g.get("loves"), points(g.get("liked_score")), g.get("dislikes"),
                    points(g.get("disliked_score")), whole(g.get("avg_score")),
                    g.get("plays"), g.get("players"), whole(g.get("perfect"))));
        }
        StringBuilder likes = new StringBuilder();
        for (Map<String, Object> l : store.recentLikes()) {
            likes.append("<tr><td>%s<td>%s<td>%s<td>%s<td>%s".formatted(l.get("at"), name(l), points(l.get("score")),
                    l.get("twist"), whole(l.get("rate")) > 0 ? "👍" : "👎"));
        }
        StringBuilder days = new StringBuilder();
        List<Map<String, Object>> daily = store.daily();
        for (int i = daily.size() - 1; i >= 0; i--) {
            Map<String, Object> d = daily.get(i);
            days.append("<tr><td>%s<td>%s명<td>%s명<td>%s판<td>%s판".formatted(d.get("day"), d.get("players"), d.get("new"),
                    d.get("plays"), d.get("runs")));
        }
        StringBuilder recent = new StringBuilder();
        for (Map<String, Object> p : store.recentPlays()) {
            recent.append("<tr><td>%s<td>%s<td>%s<td>%s점<td>%s".formatted(p.get("at"), p.get("who"),
                    ApiController.GAMES.getOrDefault((String) p.get("game"), "뺀 게임"), p.get("score"),
                    "pick".equals(p.get("mode")) ? "골라서" : "열 판"));
        }
        String trend = chart(daily, "players", "한 사람");
        Map<String, Object> f = store.funnel();
        int started = (int) f.get("started"), finished = (int) f.get("finished");
        int[] stop = (int[]) f.get("stoppedAfter");
        StringBuilder funnel = new StringBuilder();
        int left = started;
        for (int i = 0; i < 10; i++) {
            funnel.append("<tr><td>%d번째 게임<td style=\"width:55%%\"><span class=bar style=\"width:%d%%\"></span> %d번<td>%d번 그만둠"
                    .formatted(i + 1, started == 0 ? 0 : 100 * left / started, left, stop[i]));
            left -= stop[i];
        }
        Map<String, Object> rf = store.runFunnel();
        int[] dn = (int[]) rf.get("done");
        int rs = java.util.Arrays.stream(dn).sum();
        StringBuilder exact = new StringBuilder();
        int alive = rs;
        for (int i = 0; i < 10; i++) {
            exact.append("<tr><td>%d번째 게임<td style=\"width:55%%\"><span class=bar style=\"width:%d%%\"></span> %d번 시작<td>%d번 그만둠"
                    .formatted(i + 1, rs == 0 ? 0 : 100 * alive / rs, alive, dn[i]));
            alive -= dn[i];
        }
        StringBuilder rdays = new StringBuilder();
        for (Map<String, Object> d : (List<Map<String, Object>>) rf.get("days")) {
            long st = whole(d.get("started")), fi = whole(d.get("finished"));
            rdays.append("<tr><td>%s<td>%d번<td>%d번<td>%d%%".formatted(d.get("day"), st, fi, st == 0 ? 0 : 100 * fi / st));
        }
        String exactHtml = rs == 0 ? "<p>새 기록 방식으로 쌓인 도전이 아직 없어요.</p>"
                : "<p>열 판 도전 %d번 중 %d번 완주 (%d%%)</p><div class=wrap><table>%s</table></div><div class=wrap><table><tr><th>날짜<th>시작<th>완주<th>완주율%s</table></div>"
                        .formatted(rs, dn[10], 100 * dn[10] / rs, exact, rdays);
        StringBuilder picks = new StringBuilder();
        for (Map<String, Object> pk : store.picks()) {
            long ss = whole(pk.get("sessions")), pl = whole(pk.get("players"));
            picks.append("<tr><td>%s<td>%d번<td>%d명<td>%.1f번<td>%d%%<td>%s".formatted(name(pk), ss, pl,
                    pl == 0 ? 0.0 : (double) ss / pl, ss == 0 ? 0 : 100 * whole(pk.get("full")) / ss, points(pk.get("avg_score"))));
        }
        StringBuilder oldPicks = new StringBuilder();
        for (Map<String, Object> pk : store.oldPicks()) {
            oldPicks.append("<tr><td>%s<td>%s판<td>%s명".formatted(name(pk), pk.get("plays"), pk.get("players")));
        }
        String picksHtml = (picks.isEmpty() ? "<p>새 기록 방식으로 쌓인 기록이 아직 없어요.</p>"
                : "<div class=wrap><table><tr><th>게임<th>고른 횟수<th>사람<th>1인당<th>세 판 다 함<th>평균%s</table></div>".formatted(picks))
                + "<details><summary>예전 기록 (시작을 안 남기던 때)</summary><table><tr><th>게임<th>판<th>사람%s</table></details>".formatted(oldPicks);
        String funnelHtml = "<p>열 판 도전 %d번 중 %d번 완주 (%d%%) · 골라서 한 판 %s · 열 판으로 한 판 %s</p><table>%s</table>"
                .formatted(started, finished, started == 0 ? 0 : 100 * finished / started, f.get("pickPlays"),
                        f.get("runPlays"), funnel);
        return STYLE + """
                <title>한입 게임 현황</title>%s
                <h1>한입 게임 현황</h1>
                <p>사람 %s명 · 게임 %s번 · 완주 %s판 · 평균 총점 %s점 · 공유 %s번 · 마지막 플레이 %s</p>
                <p>후원 버튼: 완주한 %s명 중 %s명이 누름 (모두 %s번)</p>
                <div class=wrap><table><tr><th>게임<th>👍<th>👍 때 평균<th>👎<th>👎 때 평균<th>전체 평균<th>플레이<th>사람<th>100점 비율%s</table></div>
                <h2>최근 평가</h2>
                <table><tr><th>언제<th>게임<th>점수<th>변주<th>평가%s</table>
                <h2>열 판 완주</h2>%s
                <details><summary>예전 기록 추정 (시작을 안 남기던 때, 5분 안에 이어서 한 판을 한 도전으로 묶음)</summary>%s</details>
                <h2>단품 인기 (골라서 하기)</h2>%s
                <h2>사람 추이</h2>%s
                <details open><summary>날짜별</summary><table><tr><th>날짜<th>한 사람<th>처음 온 사람<th>플레이<th>완주%s</table></details>
                <h2>최근 플레이 50개</h2>
                <table><tr><th>언제<th>누구<th>게임<th>점수<th>방식%s</table>"""
                .formatted(tabs(false), s.get("players"), s.get("plays"), s.get("runs"), whole(s.get("avg_total")),
                        s.get("shares"), s.get("last_play"), s.get("finishers"), s.get("tippers"), s.get("tips"), rows, likes, exactHtml, funnelHtml, picksHtml, trend, days, recent);
    }

    private String jellyPage() {
        Map<String, Object> s = jelly.summary();
        StringBuilder spread = new StringBuilder();
        List<Map<String, Object>> sp = jelly.spread();
        long most = sp.stream().mapToLong(r -> whole(r.get("n"))).max().orElse(1);
        for (Map<String, Object> r : sp) {
            long lo = whole(r.get("lo"));
            spread.append("<tr><td>%d~%d단계<td style=\"width:60%%\"><span class=bar style=\"width:%d%%\"></span> %s명"
                    .formatted(lo, lo + 9, 100 * whole(r.get("n")) / most, r.get("n")));
        }
        StringBuilder players = new StringBuilder();
        for (Map<String, Object> p : jelly.players()) {
            players.append("<tr><td>%s<td>%s단계<td>%s일<td>%s판<td>%s번<td>%s분<td>%s".formatted(p.get("who"),
                    p.get("now_stage"), p.get("days"), p.get("clears"), p.get("hints"), whole(p.get("mins")),
                    p.get("last")));
        }
        List<Map<String, Object>> st = jelly.stages();
        StringBuilder hard = new StringBuilder();
        st.stream().filter(r -> whole(r.get("started")) > 0)
                .sorted((a, b) -> Double.compare(pain(b), pain(a))).limit(10)
                .forEach(r -> hard.append(stageRow(r)));
        StringBuilder all = new StringBuilder();
        st.forEach(r -> all.append(stageRow(r)));
        StringBuilder days = new StringBuilder();
        for (Map<String, Object> d : jelly.days()) {
            days.append("<tr><td>%s<td>%s수<td>%s명<td>%s명<td>%s<td>%s<td>%s".formatted(d.get("day"), d.get("par"),
                    d.get("started"), d.get("cleared"), secs(d.get("secs")), num(d.get("hints")),
                    num(d.get("retries"))));
        }
        List<Map<String, Object>> jd = jelly.daily();
        StringBuilder jdays = new StringBuilder();
        for (int i = jd.size() - 1; i >= 0; i--) {
            Map<String, Object> d = jd.get(i);
            jdays.append("<tr><td>%s<td>%s명<td>%s명<td>%s판<td>%s판".formatted(d.get("day"), d.get("players"), d.get("new"),
                    d.get("starts"), d.get("clears")));
        }
        StringBuilder jrecent = new StringBuilder();
        for (Map<String, Object> e : jelly.recent()) {
            boolean day = "day".equals(e.get("mode")), clear = "clear".equals(e.get("kind"));
            jrecent.append("<tr><td>%s<td>%s<td>%s<td>%s<td>%s<td>%s".formatted(e.get("at"), e.get("who"),
                    day ? e.get("day") + " 일일" : e.get("stage") + "단계", clear ? "깸" : "시작",
                    clear ? secs(e.get("secs")) : "", clear ? "힌트 %s · 다시 %s · 되돌리기 %s".formatted(e.get("hints"),
                            e.get("retries"), e.get("undos")) : ""));
        }
        String jtrend = chart(jd, "players", "한 사람");
        String head = "<tr><th>단계<th>최소<th>시작<th>깸<th>깬 비율<th>걸린 시간<th>힌트<th>다시<th>되돌리기";
        return STYLE + """
                <title>젤리 뭉치기 현황</title>%s
                <h1>젤리 뭉치기 현황</h1>
                <p>사람 %s명 · 오늘 %s명 · 무한 모드 깬 판 %s · 일일 도전 깬 판 %s · 한 판 평균 %s · 가장 멀리 간 단계 %s</p>
                <h2>지금 몇 단계에 있나</h2><table>%s</table>
                <h2>사람별 (최근 순, 앞 6자리)</h2>
                <table><tr><th>누구<th>지금 단계<th>일일 깬 날<th>깬 판<th>힌트<th>한 시간<th>마지막%s</table>
                <h2>어려운 단계 10개</h2><p>깬 비율이 낮고 힌트·다시 하기가 많은 순. 숫자는 깬 판의 평균</p>
                <table>%s%s</table>
                <details><summary>모든 단계 보기</summary><table>%s%s</table></details>
                <h2>일일 도전</h2>
                <table><tr><th>날짜<th>최소<th>시작<th>깸<th>걸린 시간<th>힌트<th>다시%s</table>
                <h2>사람 추이</h2>%s
                <details open><summary>날짜별</summary><table><tr><th>날짜<th>한 사람<th>처음 온 사람<th>시작<th>깸%s</table></details>
                <h2>최근 기록 50개</h2>
                <table><tr><th>언제<th>누구<th>판<th>무엇<th>걸린 시간<th>도움%s</table>"""
                .formatted(tabs(true), s.get("players"), s.get("today"), num(s.get("run_clears")),
                        num(s.get("day_clears")), secs(s.get("avg_secs")),
                        s.get("top_stage") == null ? "–" : s.get("top_stage") + "단계",
                        spread, players, head, hard, head, all, days, jtrend, jdays, jrecent);
    }

    /** 높을수록 어려운 단계: 못 깬 비율과 힌트, 다시 하기 */
    private static double pain(Map<String, Object> r) {
        double started = whole(r.get("started")), cleared = whole(r.get("cleared"));
        return (1 - cleared / started) * 3 + dbl(r.get("hints")) + dbl(r.get("retries")) * .5;
    }

    private static String stageRow(Map<String, Object> r) {
        long started = whole(r.get("started")), cleared = whole(r.get("cleared"));
        return "<tr><td>%s<td>%s수<td>%s명<td>%s명<td>%s%%<td>%s<td>%s<td>%s<td>%s".formatted(r.get("stage"),
                r.get("par"), started, cleared, started == 0 ? 0 : 100 * cleared / started, secs(r.get("secs")),
                num(r.get("hints")), num(r.get("retries")), num(r.get("undos")));
    }

    private static String secs(Object v) {
        if (v == null) {
            return "–";
        }
        long s = whole(v);
        return s < 60 ? s + "초" : s / 60 + "분 " + s % 60 + "초";
    }

    private static String num(Object v) {
        return v == null ? "–" : v instanceof Double d && d % 1 != 0 ? String.valueOf(d) : String.valueOf(whole(v));
    }

    private static double dbl(Object v) {
        return v instanceof Number n ? n.doubleValue() : 0;
    }

    /** 누적 사람 수(선)와 날짜별 값(막대). 날짜가 비면 빈 문자열 */
    static String chart(List<Map<String, Object>> rows, String barKey, String barName) {
        if (rows.isEmpty()) {
            return "<p>아직 기록이 없어요.</p>";
        }
        int n = rows.size(), w = 860, h = 210, top = 30, bottom = 28;
        long[] cum = new long[n];
        long[] bar = new long[n];
        long total = 0;
        for (int i = 0; i < n; i++) {
            total += whole(rows.get(i).get("new"));
            cum[i] = total;
            bar[i] = whole(rows.get(i).get(barKey));
        }
        long maxBar = Math.max(1, java.util.Arrays.stream(bar).max().orElse(1));
        double step = (double) w / n, ih = h - top - bottom;
        StringBuilder svg = new StringBuilder("<svg viewBox=\"0 0 %d %d\" style=\"width:100%%;height:auto\" role=\"img\">".formatted(w, h));
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < n; i++) {
            double bh = ih * bar[i] / maxBar, x = i * step;
            svg.append("<rect x=\"%.1f\" y=\"%.1f\" width=\"%.1f\" height=\"%.1f\" rx=\"3\" fill=\"#ffc83a\"><title>%s %s %d</title></rect>"
                    .formatted(x + step * .15, top + ih - bh, step * .7, bh, rows.get(i).get("day"), barName, bar[i]));
            double y = top + ih - ih * cum[i] / Math.max(1, total);
            line.append(i == 0 ? "M" : "L").append("%.1f %.1f ".formatted(x + step / 2, y));
            svg.append("<circle cx=\"%.1f\" cy=\"%.1f\" r=\"4\" fill=\"#e8354f\"><title>%s 누적 %d명</title></circle>"
                    .formatted(x + step / 2, y, rows.get(i).get("day"), cum[i]));
            if (n <= 16 || i % Math.ceil(n / 16.0) == 0) {
                svg.append("<text x=\"%.1f\" y=\"%d\" font-size=\"12\" text-anchor=\"middle\" fill=\"currentColor\">%s</text>"
                        .formatted(x + step / 2, h - 8, String.valueOf(rows.get(i).get("day")).substring(5)));
            }
        }
        svg.append("<path d=\"").append(line).append("\" fill=\"none\" stroke=\"#e8354f\" stroke-width=\"3\"/>");
        svg.append("<text x=\"4\" y=\"12\" font-size=\"12\" fill=\"#e8354f\">누적 %d명</text>".formatted(total));
        svg.append("<text x=\"%d\" y=\"12\" font-size=\"12\" text-anchor=\"end\" fill=\"currentColor\">막대: 날짜별 %s (최대 %d)</text></svg>"
                .formatted(w - 4, barName, maxBar));
        return svg.toString();
    }

    private static String name(Map<String, Object> row) {
        return ApiController.GAMES.getOrDefault((String) row.get("game"), "이름 없음");
    }

    private static String points(Object v) {
        return v == null ? "–" : whole(v) + "점";
    }

    private static long whole(Object v) {
        return v instanceof Number n ? n.longValue() : 0;
    }
}
