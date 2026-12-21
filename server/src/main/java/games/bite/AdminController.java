package games.bite;

import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 이 컴퓨터에서만 열리는 현황 화면: http://localhost:8787/admin */
@RestController
public class AdminController {

    private final ScoreStore store;

    public AdminController(ScoreStore store) {
        this.store = store;
    }

    @GetMapping(value = "/admin", produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
    public String admin() {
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
        return """
                <!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
                <title>한입 게임 현황</title>
                <style>body{font:16px/1.5 system-ui;max-width:860px;margin:32px auto;padding:0 16px;color-scheme:light dark}
                table{width:100%%;border-collapse:collapse}th,td{padding:8px;text-align:right;border-bottom:1px solid #8884}
                th:first-child,td:first-child{text-align:left}</style>
                <h1>한입 게임 현황</h1>
                <p>사람 %s명 · 게임 %s번 · 완주 %s판 · 평균 총점 %s점 · 공유 %s번</p>
                <p>후원 버튼: 완주한 %s명 중 %s명이 누름 (모두 %s번)</p>
                <table><tr><th>게임<th>👍<th>👍 때 평균<th>👎<th>👎 때 평균<th>전체 평균<th>플레이<th>사람<th>100점 비율%s</table>
                <h2>최근 평가</h2>
                <table><tr><th>언제<th>게임<th>점수<th>변주<th>평가%s</table>"""
                .formatted(s.get("players"), s.get("plays"), s.get("runs"), whole(s.get("avg_total")),
                        s.get("shares"), s.get("finishers"), s.get("tippers"), s.get("tips"), rows, likes);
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
