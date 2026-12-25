package games.bite;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ScoreStore {

    private final JdbcClient jdbc;
    private final int minSamples;

    public ScoreStore(JdbcClient jdbc, @Value("${bite.min-samples}") int minSamples) {
        this.jdbc = jdbc;
        this.minSamples = minSamples;
        for (String ddl : List.of(
                """
                CREATE TABLE IF NOT EXISTS plays (
                  id INTEGER PRIMARY KEY, at TEXT NOT NULL, ver INTEGER NOT NULL, player TEXT NOT NULL,
                  game TEXT NOT NULL, score INTEGER NOT NULL, mode TEXT NOT NULL)""",
                "CREATE INDEX IF NOT EXISTS plays_rank ON plays (ver, game, score)",
                """
                CREATE TABLE IF NOT EXISTS runs (
                  id INTEGER PRIMARY KEY, at TEXT NOT NULL, ver INTEGER NOT NULL, player TEXT NOT NULL,
                  total INTEGER NOT NULL)""",
                "CREATE INDEX IF NOT EXISTS runs_rank ON runs (ver, total)",
                """
                CREATE TABLE IF NOT EXISTS loves (
                  player TEXT NOT NULL, game TEXT NOT NULL, at TEXT NOT NULL, PRIMARY KEY (player, game))""",
                """
                CREATE TABLE IF NOT EXISTS likes (
                  pid TEXT PRIMARY KEY, at TEXT NOT NULL, player TEXT NOT NULL, ver INTEGER NOT NULL,
                  game TEXT NOT NULL, score INTEGER NOT NULL, mode TEXT NOT NULL, twist TEXT NOT NULL,
                  src TEXT NOT NULL, rate INTEGER NOT NULL DEFAULT 1)""",
                "CREATE INDEX IF NOT EXISTS likes_game ON likes (game)",
                """
                CREATE TABLE IF NOT EXISTS shares (
                  id INTEGER PRIMARY KEY, at TEXT NOT NULL, player TEXT NOT NULL, total INTEGER NOT NULL)""",
                """
                CREATE TABLE IF NOT EXISTS tips (
                  id INTEGER PRIMARY KEY, at TEXT NOT NULL, player TEXT NOT NULL, total INTEGER NOT NULL)""")) {
            jdbc.sql(ddl).update();
        }
        // 한 번의 도전(열 판 또는 골라서 세 판). 시작할 때 남겨서 중간에 그만둔 것도 센다
        jdbc.sql("""
                CREATE TABLE IF NOT EXISTS sessions (
                  rid TEXT PRIMARY KEY, at TEXT NOT NULL, player TEXT NOT NULL, mode TEXT NOT NULL, game TEXT NOT NULL)""")
                .update();
        // 플레이가 어느 도전의 몇 번째 게임인지. 예전 기록에는 없다
        if (count("SELECT count(*) FROM pragma_table_info('plays') WHERE name = 'rid'") == 0) {
            jdbc.sql("ALTER TABLE plays ADD COLUMN rid TEXT").update();
            jdbc.sql("ALTER TABLE plays ADD COLUMN idx INTEGER").update();
        }
        jdbc.sql("CREATE INDEX IF NOT EXISTS plays_rid ON plays (rid)").update();
        // 싫어요가 생기기 전에 만든 표에는 rate가 없다
        if (count("SELECT count(*) FROM pragma_table_info('likes') WHERE name = 'rate'") == 0) {
            jdbc.sql("ALTER TABLE likes ADD COLUMN rate INTEGER NOT NULL DEFAULT 1").update();
        }
    }

    public Rank addPlay(int ver, String player, String game, int score, String mode, String rid, Integer idx) {
        jdbc.sql("INSERT INTO plays (at, ver, player, game, score, mode, rid, idx) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
                .params(now(), ver, player, game, score, mode, rid, idx).update();
        int n = count("SELECT count(*) FROM plays WHERE ver = ? AND game = ?", ver, game);
        int better = count("SELECT count(*) FROM plays WHERE ver = ? AND game = ? AND score > ?", ver, game, score);
        return rank(n, better);
    }

    public Rank addRun(int ver, String player, int total) {
        jdbc.sql("INSERT INTO runs (at, ver, player, total) VALUES (?, ?, ?, ?)")
                .params(now(), ver, player, total).update();
        int n = count("SELECT count(*) FROM runs WHERE ver = ?", ver);
        int better = count("SELECT count(*) FROM runs WHERE ver = ? AND total > ?", ver, total);
        return rank(n, better);
    }

    /** 플레이마다 평가 하나. pid는 그 플레이의 번호라, 다시 누르면 마지막 것으로 바뀐다. */
    public void setLike(ApiController.Like l) {
        if (l.value() != 0) {
            jdbc.sql("""
                    INSERT INTO likes (pid, at, player, ver, game, score, mode, twist, src, rate)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (pid) DO UPDATE SET rate = excluded.rate WHERE player = excluded.player""")
                    .params(l.pid(), now(), l.player(), l.ver(), l.game(), l.score(), l.mode(), l.twist(), l.src(),
                            l.value())
                    .update();
        } else {
            jdbc.sql("DELETE FROM likes WHERE pid = ? AND player = ?").params(l.pid(), l.player()).update();
        }
    }

    public List<Map<String, Object>> recentLikes() {
        return jdbc.sql("""
                SELECT strftime('%m-%d %H:%M', at, 'localtime') AS at, game, score, twist, rate
                FROM likes ORDER BY likes.at DESC LIMIT 60""").query().listOfRows().stream().filter(ScoreStore::live).limit(30).toList();
    }

    /** 예전 버전의 게임별 재밌음. 아직 새로고침하지 않은 화면에서 온다. */
    public void setLove(String player, String game, boolean on) {
        if (on) {
            jdbc.sql("INSERT INTO loves (player, game, at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
                    .params(player, game, now()).update();
        } else {
            jdbc.sql("DELETE FROM loves WHERE player = ? AND game = ?").params(player, game).update();
        }
    }

    public void addShare(String player, int total) {
        jdbc.sql("INSERT INTO shares (at, player, total) VALUES (?, ?, ?)").params(now(), player, total).update();
    }

    /** 후원 버튼을 누른 기록. 실제 결제는 없다. */
    public void addTip(String player, int total) {
        jdbc.sql("INSERT INTO tips (at, player, total) VALUES (?, ?, ?)").params(now(), player, total).update();
    }

    public Map<String, Object> summary() {
        return jdbc.sql("""
                SELECT (SELECT count(DISTINCT player) FROM plays) AS players, (SELECT count(*) FROM plays) AS plays,
                       (SELECT count(*) FROM runs) AS runs, (SELECT count(*) FROM shares) AS shares,
                       (SELECT count(*) FROM tips) AS tips, (SELECT count(DISTINCT player) FROM tips) AS tippers,
                       (SELECT count(DISTINCT player) FROM runs) AS finishers,
                       (SELECT coalesce(round(avg(total)), 0) FROM runs) AS avg_total,
                       (SELECT strftime('%m-%d %H:%M', max(at), 'localtime') FROM plays) AS last_play""").query().singleRow();
    }

    public List<Map<String, Object>> games() {
        return jdbc.sql("""
                SELECT p.game AS game, count(*) AS plays, count(DISTINCT p.player) AS players,
                       round(avg(p.score)) AS avg_score, round(100.0 * sum(p.score = 100) / count(*)) AS perfect,
                       (SELECT count(*) FROM loves l WHERE l.game = p.game)
                         + (SELECT count(*) FROM likes k WHERE k.game = p.game AND k.rate = 1) AS loves,
                       (SELECT count(*) FROM likes k WHERE k.game = p.game AND k.rate = -1) AS dislikes,
                       (SELECT round(avg(k.score)) FROM likes k WHERE k.game = p.game AND k.rate = 1) AS liked_score,
                       (SELECT round(avg(k.score)) FROM likes k WHERE k.game = p.game AND k.rate = -1) AS disliked_score
                FROM plays p GROUP BY p.game ORDER BY loves DESC, plays DESC""").query().listOfRows().stream().filter(ScoreStore::live).toList();
    }

    /** 게임과 점수 버전별. 점수 기준을 바꾼 뒤의 효과를 따로 보려고 쓴다 */
    public List<Map<String, Object>> gamesByVersion() {
        return jdbc.sql("""
                SELECT game, ver, count(*) AS plays, count(DISTINCT player) AS players, round(avg(score)) AS avg_score,
                       round(100.0 * sum(score = 100) / count(*)) AS perfect, round(100.0 * sum(score <= 15) / count(*)) AS low,
                       strftime('%m-%d', min(at), 'localtime') AS since
                FROM plays GROUP BY game, ver ORDER BY game, ver""").query().listOfRows().stream().filter(ScoreStore::live).toList();
    }

    /** 나보다 잘한 기록 바로 다음 자리. place는 등수, top은 상위 몇 %(기록이 적으면 null). */
    Rank rank(int n, int better) {
        return new Rank(n, better + 1, n < minSamples ? null : Math.max(1, (int) Math.ceil(100.0 * (better + 1) / n)));
    }

    /** 날짜별: 플레이, 그날 한 사람, 그날 처음 온 사람, 완주 */
    public List<Map<String, Object>> daily() {
        return jdbc.sql("""
                WITH f AS (SELECT player, date(min(at), 'localtime') AS d FROM plays GROUP BY player)
                SELECT date(p.at, 'localtime') AS day, count(*) AS plays, count(DISTINCT p.player) AS players,
                       (SELECT count(*) FROM f WHERE f.d = date(p.at, 'localtime')) AS new,
                       (SELECT count(*) FROM runs r WHERE date(r.at, 'localtime') = date(p.at, 'localtime')) AS runs
                FROM plays p GROUP BY day ORDER BY day""").query().listOfRows();
    }

    public List<Map<String, Object>> recentPlays() {
        return jdbc.sql("""
                SELECT strftime('%m-%d %H:%M', at, 'localtime') AS at, substr(player, 1, 6) AS who, game, score, mode
                FROM plays ORDER BY id DESC LIMIT 50""").query().listOfRows();
    }

    /**
     * '열 판' 도전을 기록에서 다시 묶는다. 시작은 따로 남기지 않아서, 한 사람이 5분 안에 이어서 한 '열 판' 게임들을
     * 한 번의 도전으로 본다. 완주(runs)가 그 사이에 찍혔으면 끝까지 한 것.
     * stopped[i]는 i+1번째 게임까지 하고 그만둔 도전 수.
     */
    public Map<String, Object> funnel() {
        List<Map<String, Object>> rows = jdbc.sql("""
                SELECT player, CAST(strftime('%s', at) AS INTEGER) AS t FROM plays WHERE mode = 'run' AND rid IS NULL ORDER BY player, at""")
                .query().listOfRows();
        Map<String, List<Long>> done = new java.util.HashMap<>();
        for (Map<String, Object> r : jdbc.sql("SELECT player, CAST(strftime('%s', at) AS INTEGER) AS t FROM runs")
                .query().listOfRows()) {
            done.computeIfAbsent((String) r.get("player"), k -> new java.util.ArrayList<>()).add(((Number) r.get("t")).longValue());
        }
        int[] stopped = new int[10];
        int started = 0, finished = 0;
        String who = null;
        long first = 0, last = 0;
        int n = 0;
        for (int i = 0; i <= rows.size(); i++) {
            Map<String, Object> r = i < rows.size() ? rows.get(i) : null;
            String p = r == null ? null : (String) r.get("player");
            long t = r == null ? 0 : ((Number) r.get("t")).longValue();
            boolean cut = r == null || !p.equals(who) || t - last > 300 || n == 10;
            if (cut && n > 0) {
                started++;
                long a = first, b = last;
                boolean ok = n == 10 && done.getOrDefault(who, List.of()).stream().anyMatch(x -> x >= a && x <= b + 120);
                if (ok) {
                    finished++;
                } else {
                    stopped[Math.min(n, 10) - 1]++;
                }
                n = 0;
            }
            if (r == null) {
                break;
            }
            if (n == 0) {
                first = t;
            }
            who = p;
            last = t;
            n++;
        }
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("started", started);
        m.put("finished", finished);
        m.put("stoppedAfter", stopped);
        m.put("pickPlays", count("SELECT count(*) FROM plays WHERE mode = 'pick'"));
        m.put("runPlays", count("SELECT count(*) FROM plays WHERE mode = 'run'"));
        return m;
    }

    public void addSession(String rid, String player, String mode, String game) {
        jdbc.sql("INSERT INTO sessions (rid, at, player, mode, game) VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING")
                .params(rid, now(), player, mode, game).update();
    }

    /**
     * 시작을 기록한 열 판 도전. done[i]는 i개 게임을 마치고 그만둔 수(0은 첫 게임 도중), done[10]은 완주.
     * 게임 이름별로 그 게임에서 그만둔 수도 센다(마치지 못한 바로 다음 게임).
     */
    public Map<String, Object> runFunnel() {
        int[] done = new int[11];
        for (Map<String, Object> r : jdbc.sql("""
                SELECT coalesce((SELECT max(idx) FROM plays p WHERE p.rid = s.rid), 0) AS n
                FROM sessions s WHERE s.mode = 'run'""").query().listOfRows()) {
            done[(int) Math.min(10, whole(r.get("n")))]++;
        }
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("done", done);
        m.put("days", jdbc.sql("""
                SELECT date(s.at, 'localtime') AS day, count(*) AS started,
                       sum((SELECT max(idx) FROM plays p WHERE p.rid = s.rid) = 10) AS finished
                FROM sessions s WHERE s.mode = 'run' GROUP BY day ORDER BY day DESC LIMIT 14""").query().listOfRows());
        return m;
    }

    /** 골라서 한 게임별: 몇 번 골랐나, 몇 명이, 세 판을 다 했나, 한 사람이 몇 번 골랐나 */
    public List<Map<String, Object>> picks() {
        return jdbc.sql("""
                SELECT s.game AS game, count(*) AS sessions, count(DISTINCT s.player) AS players,
                       sum((SELECT count(*) FROM plays p WHERE p.rid = s.rid) >= 3) AS full,
                       (SELECT count(*) FROM plays p WHERE p.mode = 'pick' AND p.game = s.game) AS plays,
                       (SELECT round(avg(score)) FROM plays p WHERE p.mode = 'pick' AND p.game = s.game) AS avg_score
                FROM sessions s WHERE s.mode = 'pick' GROUP BY s.game ORDER BY sessions DESC, players DESC""")
                .query().listOfRows().stream().filter(ScoreStore::live).toList();
    }

    /** 세션 기록 전에 골라서 한 판들. 게임별 판수와 사람 수 */
    public List<Map<String, Object>> oldPicks() {
        return jdbc.sql("""
                SELECT game, count(*) AS plays, count(DISTINCT player) AS players FROM plays
                WHERE mode = 'pick' AND rid IS NULL GROUP BY game ORDER BY plays DESC""").query().listOfRows()
                .stream().filter(ScoreStore::live).toList();
    }

    private static long whole(Object v) {
        return v instanceof Number n ? n.longValue() : 0;
    }

    /** 지금 게임에 있는 것만. 뺀 게임 기록은 지우지 않고 현황에서만 숨긴다 */
    private static boolean live(Map<String, Object> row) {
        return ApiController.GAMES.containsKey((String) row.get("game"));
    }

    private int count(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Integer.class).single();
    }

    private static String now() {
        return Instant.now().toString();
    }

    public record Rank(int n, int place, Integer top) {}
}
