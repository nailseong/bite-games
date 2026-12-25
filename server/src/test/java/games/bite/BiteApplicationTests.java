package games.bite;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"bite.db=build/test-${random.uuid}.db", "bite.rate-per-minute=60",
                // 열쇠 "test"의 SHA-256
                "bite.stats-key-sha256=9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08"})
class BiteApplicationTests {

    private static final String ORIGIN = "https://nailseong.github.io";

    @Value("${local.server.port}")
    int port;

    @Autowired
    ScoreStore store;

    private final HttpClient http = HttpClient.newHttpClient();

    /** ip마다 요청 한도가 따로라 테스트끼리 섞이지 않게 다른 주소를 쓴다. */
    private HttpResponse<String> post(String ip, String path, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json").header("Origin", ORIGIN).header("X-Forwarded-For", ip)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String... headers) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (headers.length > 0) {
            b.headers(headers);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String play(String game, Object score) {
        return "{\"player\":\"%s\",\"ver\":1,\"game\":\"%s\",\"score\":%s,\"mode\":\"run\"}"
                .formatted(UUID.randomUUID(), game, score);
    }

    @Test
    void 기록이_서른_개가_되면_상위_퍼센트를_준다() throws Exception {
        for (int i = 1; i <= 29; i++) {
            assertThat(post("1.1.1.1", "/api/plays", play("half", i)).body())
                    .contains("\"place\":1,").contains("\"top\":null");
        }
        HttpResponse<String> best = post("1.1.1.1", "/api/plays", play("half", 90));
        assertThat(best.statusCode()).isEqualTo(200);
        assertThat(best.body()).contains("\"n\":30").contains("\"place\":1,").contains("\"top\":4");
        assertThat(best.headers().firstValue("Access-Control-Allow-Origin")).contains(ORIGIN);
        assertThat(post("1.1.1.1", "/api/plays", play("half", 0)).body()).contains("\"top\":100");
    }

    @Test
    void 이상한_값은_거절한다() throws Exception {
        assertThat(post("2.2.2.2", "/api/plays", play("half", 101)).statusCode()).isEqualTo(400);
        assertThat(post("2.2.2.2", "/api/plays", play("<script>", 50)).statusCode()).isEqualTo(400);
        assertThat(post("2.2.2.2", "/api/plays", "{}").statusCode()).isEqualTo(400);
        assertThat(post("2.2.2.2", "/api/plays", "x").statusCode()).isEqualTo(400);
        assertThat(post("2.2.2.2", "/api/plays", " ".repeat(2000)).statusCode()).isEqualTo(413);
    }

    @Test
    void 너무_자주_보내면_막는다() throws Exception {
        // 도중에 분이 바뀌면 횟수가 초기화되므로 두 배까지 보내 본다
        boolean blocked = false;
        for (int i = 0; i < 125 && !blocked; i++) {
            blocked = post("3.3.3.3", "/api/shares", "{}").statusCode() == 429;
        }
        assertThat(blocked).isTrue();
        assertThat(post("4.4.4.4", "/api/shares", "{}").statusCode()).isEqualTo(400);
    }

    @Test
    void 재밌음은_한_사람이_한_번만_세고_취소할_수_있다() throws Exception {
        String player = UUID.randomUUID().toString();
        String body = "{\"player\":\"" + player + "\",\"game\":\"jelly\",\"on\":%s}";
        post("5.5.5.5", "/api/plays", play("jelly", 70));
        post("5.5.5.5", "/api/loves", body.formatted(true));
        assertThat(post("5.5.5.5", "/api/loves", body.formatted(true)).statusCode()).isEqualTo(204);
        assertThat(loves("jelly")).isEqualTo(1);
        post("5.5.5.5", "/api/loves", body.formatted(false));
        assertThat(loves("jelly")).isZero();
    }

    @Test
    void 평가는_플레이마다_점수와_함께_남고_바꾸거나_취소할_수_있다() throws Exception {
        String body = "{\"player\":\"" + UUID.randomUUID() + "\",\"pid\":\"%s\",\"ver\":2,\"game\":\"fit\","
                + "\"score\":%s,\"mode\":\"run\",\"twist\":\"%s\",\"src\":\"score\",%s}";
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        post("7.7.7.1", "/api/plays", play("fit", 40));
        assertThat(post("7.7.7.1", "/api/likes", body.formatted(first, 40, "", "\"on\":true")).statusCode())
                .isEqualTo(204);
        post("7.7.7.1", "/api/likes", body.formatted(first, 40, "", "\"rate\":1"));
        post("7.7.7.1", "/api/likes", body.formatted(second, 91, "more", "\"rate\":1"));
        assertThat(loves("fit")).isEqualTo(2);
        assertThat(get("/admin").body()).contains("<td>빈칸 조각<td>2<td>66점<td>0<td>–<td>40<td>1<td>1<td>0%");
        post("7.7.7.1", "/api/likes", body.formatted(second, 91, "more", "\"rate\":-1"));
        assertThat(get("/admin").body()).contains("<td>빈칸 조각<td>1<td>40점<td>1<td>91점<td>")
                .contains("<td>91점<td>more<td>👎");
        post("7.7.7.1", "/api/likes", body.formatted(first, 40, "", "\"rate\":0"));
        assertThat(loves("fit")).isZero();
        for (String bad : new String[] {"\"rate\":2", "\"src\":\"score\""}) {
            assertThat(post("7.7.7.1", "/api/likes", body.formatted(second, 91, "", bad)).statusCode()).isEqualTo(400);
        }
        assertThat(post("7.7.7.1", "/api/likes", body.formatted(second, 91, "<b>", "\"rate\":1")).statusCode())
                .isEqualTo(400);
        assertThat(post("7.7.7.1", "/api/likes", body.formatted("x", 91, "", "\"rate\":1")).statusCode())
                .isEqualTo(400);
    }

    private long loves(String game) {
        return store.games().stream().filter(g -> game.equals(g.get("game")))
                .mapToLong(g -> ((Number) g.get("loves")).longValue()).sum();
    }

    @Test
    void 젤리_기록이_현황_탭에_보인다() throws Exception {
        String a = UUID.randomUUID().toString(), b = UUID.randomUUID().toString();
        String run = "{\"player\":\"%s\",\"mode\":\"run\",\"stage\":%d,\"day\":\"\",\"kind\":\"%s\",\"par\":3,"
                + "\"hints\":%d,\"retries\":1,\"undos\":2,\"secs\":%d}";
        for (int i = 1; i <= 12; i++) {
            post("8.8.8.1", "/api/jelly", run.formatted(a, i, "start", 0, 0));
            assertThat(post("8.8.8.1", "/api/jelly", run.formatted(a, i, "clear", 0, 30)).statusCode()).isEqualTo(204);
        }
        post("8.8.8.1", "/api/jelly", run.formatted(b, 1, "start", 0, 0));
        post("8.8.8.1", "/api/jelly", run.formatted(b, 1, "clear", 2, 95));
        post("8.8.8.1", "/api/jelly", run.formatted(b, 2, "start", 0, 0));
        String day = "{\"player\":\"%s\",\"mode\":\"day\",\"stage\":0,\"day\":\"2026-12-22\",\"kind\":\"clear\","
                + "\"par\":6,\"hints\":0,\"retries\":0,\"undos\":0,\"secs\":40}";
        assertThat(post("8.8.8.1", "/api/jelly", day.formatted(a)).statusCode()).isEqualTo(204);
        assertThat(post("8.8.8.1", "/api/jelly", run.formatted(a, 0, "clear", 0, 1)).statusCode()).isEqualTo(400);
        assertThat(post("8.8.8.1", "/api/jelly", day.formatted(a).replace("2026-12-22", "<b>")).statusCode())
                .isEqualTo(400);
        String page = get("/admin?tab=jelly").body();
        assertThat(page).contains("젤리 뭉치기 현황").contains("사람 2명")
                .contains("<td>" + a.substring(0, 6) + "<td>13단계<td>1일<td>13판")
                .contains("<td>" + b.substring(0, 6) + "<td>2단계")
                .contains("<td>11~20단계").contains("<td>2026-12-22<td>6수<td>1명<td>1명<td>40초")
                .contains("<tr><td>2<td>3수<td>2명<td>1명<td>50%").contains("사람 추이").contains("<svg")
                .contains("<td>" + b.substring(0, 6) + "<td>2단계<td>시작");
        assertThat(get("/admin").body()).contains("href=\"/admin?tab=jelly\"");
    }

    @Test
    void 통계는_열쇠가_맞을_때만_밖에서_읽힌다() throws Exception {
        assertThat(get("/api/stats?key=test", "X-Forwarded-For", "9.9.9.9").body()).contains("\"jelly\"")
                .contains("\"bite\"").contains("\"stages\"");
        assertThat(get("/api/stats?key=nope", "X-Forwarded-For", "9.9.9.9").statusCode()).isEqualTo(404);
        assertThat(get("/api/stats", "X-Forwarded-For", "9.9.9.9").statusCode()).isEqualTo(404);
        assertThat(get("/api/admin?key=test&tab=jelly", "X-Forwarded-For", "9.9.9.9").body()).contains("젤리 뭉치기 현황")
                .contains("/api/admin?key=test");
        assertThat(get("/api/admin?key=nope", "X-Forwarded-For", "9.9.9.9").statusCode()).isEqualTo(404);
    }

    @Test
    void 도전을_시작부터_끝까지_따라간다() throws Exception {
        String me = UUID.randomUUID().toString(), run = UUID.randomUUID().toString(), quit = UUID.randomUUID().toString();
        String pick = UUID.randomUUID().toString();
        String ses = "{\"player\":\"%s\",\"rid\":\"%s\",\"mode\":\"%s\",\"game\":\"%s\"}";
        String pl = "{\"player\":\"%s\",\"ver\":2,\"game\":\"%s\",\"score\":50,\"mode\":\"%s\",\"rid\":\"%s\",\"idx\":%d}";
        assertThat(post("5.5.5.1", "/api/sessions", ses.formatted(me, run, "run", "")).statusCode()).isEqualTo(204);
        post("5.5.5.1", "/api/sessions", ses.formatted(me, quit, "run", ""));
        post("5.5.5.1", "/api/sessions", ses.formatted(me, pick, "pick", "seal"));
        for (int i = 1; i <= 10; i++) {
            assertThat(post("5.5.5.1", "/api/plays", pl.formatted(me, "half", "run", run, i)).statusCode()).isEqualTo(200);
        }
        post("5.5.5.1", "/api/plays", pl.formatted(me, "half", "run", quit, 1));
        for (int i = 1; i <= 3; i++) {
            post("5.5.5.1", "/api/plays", pl.formatted(me, "seal", "pick", pick, i));
        }
        assertThat(post("5.5.5.1", "/api/sessions", ses.formatted(me, run, "pick", "")).statusCode()).isEqualTo(400);
        assertThat(post("5.5.5.1", "/api/plays", pl.formatted(me, "half", "run", run, 11)).statusCode()).isEqualTo(400);
        String page = get("/admin").body();
        assertThat(page).contains("열 판 도전 2번 중 1번 완주 (50%)").contains("<tr><td>2번째 게임")
                .contains("<td>물개 균형<td>1번<td>1명<td>1.0번<td>100%");
    }

    @Test
    void 완주와_공유가_현황에_보이고_현황은_밖에서_안_열린다() throws Exception {
        String player = UUID.randomUUID().toString();
        assertThat(post("6.6.6.6", "/api/runs", "{\"player\":\"" + player + "\",\"ver\":1,\"total\":640}").body())
                .contains("\"n\":1").contains("\"top\":null");
        post("6.6.6.6", "/api/shares", "{\"player\":\"" + player + "\",\"total\":640}");
        for (int i = 0; i < 2; i++) {
            assertThat(post("6.6.6.6", "/api/tips", "{\"player\":\"" + player + "\",\"total\":640}").statusCode())
                    .isEqualTo(204);
        }
        assertThat(post("6.6.6.6", "/api/plays", play("pair", 80)).statusCode()).isEqualTo(200);
        HttpResponse<String> admin = get("/admin");
        assertThat(admin.statusCode()).isEqualTo(200);
        assertThat(admin.body()).contains("완주 1판").contains("평균 총점 640점").contains("공유 1번")
                .contains("완주한 1명 중 1명이 누름 (모두 2번)")
                .contains("<td>짝꿍 찾기<td>").doesNotContain("<td>pair<td>").contains("사람 추이")
                .contains("<td>짝꿍 찾기<td>80점<td>열 판");
        assertThat(get("/admin", "X-Forwarded-For", "7.7.7.7").statusCode()).isEqualTo(404);
        assertThat(get("/api/health", "X-Forwarded-For", "7.7.7.7").body()).contains("true");
    }
}
