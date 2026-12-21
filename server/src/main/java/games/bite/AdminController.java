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
            rows.append("<tr><td>%s<td>%s<td>%s<td>%s<td>%s<td>%s%%".formatted(
                    ApiController.GAMES.getOrDefault((String) g.get("game"), "이름 없음"),
                    g.get("loves"), g.get("plays"), g.get("players"),
                    whole(g.get("avg_score")), whole(g.get("perfect"))));
        }
        return """
                <!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
                <title>한입 게임 현황</title>
                <style>body{font:16px/1.5 system-ui;max-width:720px;margin:32px auto;padding:0 16px;color-scheme:light dark}
                table{width:100%%;border-collapse:collapse}th,td{padding:8px;text-align:right;border-bottom:1px solid #8884}
                th:first-child,td:first-child{text-align:left}</style>
                <h1>한입 게임 현황</h1>
                <p>사람 %s명 · 게임 %s번 · 완주 %s판 · 평균 총점 %s점 · 공유 %s번</p>
                <p>후원 버튼: 완주한 %s명 중 %s명이 누름 (모두 %s번)</p>
                <table><tr><th>게임<th>재밌음<th>플레이<th>사람<th>평균<th>100점 비율%s</table>"""
                .formatted(s.get("players"), s.get("plays"), s.get("runs"), whole(s.get("avg_total")),
                        s.get("shares"), s.get("finishers"), s.get("tippers"), s.get("tips"), rows);
    }

    private static long whole(Object v) {
        return v instanceof Number n ? n.longValue() : 0;
    }
}
