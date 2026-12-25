package games.bite;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 젤리 뭉치기 기록. 판을 열 때(start)와 깼을 때(clear) 한 줄씩 남는다. */
@Repository
public class JellyStore {

    private final JdbcClient jdbc;

    public JellyStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
        jdbc.sql("""
                CREATE TABLE IF NOT EXISTS jelly (
                  id INTEGER PRIMARY KEY, at TEXT NOT NULL, player TEXT NOT NULL, mode TEXT NOT NULL,
                  stage INTEGER NOT NULL, day TEXT NOT NULL, kind TEXT NOT NULL, par INTEGER NOT NULL,
                  hints INTEGER NOT NULL, retries INTEGER NOT NULL, undos INTEGER NOT NULL, secs INTEGER NOT NULL)""")
                .update();
        jdbc.sql("CREATE INDEX IF NOT EXISTS jelly_stage ON jelly (mode, stage, kind)").update();
        jdbc.sql("CREATE INDEX IF NOT EXISTS jelly_player ON jelly (player, at)").update();
    }

    public void add(ApiController.Jelly j) {
        jdbc.sql("""
                INSERT INTO jelly (at, player, mode, stage, day, kind, par, hints, retries, undos, secs)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(Instant.now().toString(), j.player(), j.mode(), j.stage(), j.day(), j.kind(), j.par(),
                        j.hints(), j.retries(), j.undos(), j.secs())
                .update();
    }

    public Map<String, Object> summary() {
        return jdbc.sql("""
                SELECT count(DISTINCT player) AS players,
                       count(DISTINCT CASE WHEN date(at, 'localtime') = date('now', 'localtime') THEN player END) AS today,
                       sum(kind = 'clear' AND mode = 'run') AS run_clears, sum(kind = 'clear' AND mode = 'day') AS day_clears,
                       round(avg(CASE WHEN kind = 'clear' THEN secs END)) AS avg_secs,
                       (SELECT max(stage) FROM jelly WHERE kind = 'clear' AND mode = 'run') AS top_stage
                FROM jelly""").query().singleRow();
    }

    /** 사람마다 지금 단계(깬 가장 높은 단계 + 1), 일일 도전 깬 날 수, 마지막으로 한 때 */
    public List<Map<String, Object>> players() {
        return jdbc.sql("""
                SELECT substr(player, 1, 6) AS who,
                       coalesce(max(CASE WHEN mode = 'run' AND kind = 'clear' THEN stage END), 0) + 1 AS now_stage,
                       count(DISTINCT CASE WHEN mode = 'day' AND kind = 'clear' THEN day END) AS days,
                       sum(kind = 'clear') AS clears, sum(CASE WHEN kind = 'clear' THEN hints ELSE 0 END) AS hints,
                       round(sum(CASE WHEN kind = 'clear' THEN secs ELSE 0 END) / 60.0) AS mins,
                       strftime('%m-%d %H:%M', max(at), 'localtime') AS last
                FROM jelly GROUP BY player ORDER BY max(at) DESC LIMIT 50""").query().listOfRows();
    }

    /** 지금 단계를 10단계씩 묶은 사람 수 */
    public List<Map<String, Object>> spread() {
        return jdbc.sql("""
                SELECT (now_stage - 1) / 10 * 10 + 1 AS lo, count(*) AS n FROM (
                  SELECT coalesce(max(CASE WHEN mode = 'run' AND kind = 'clear' THEN stage END), 0) + 1 AS now_stage
                  FROM jelly GROUP BY player)
                GROUP BY lo ORDER BY lo""").query().listOfRows();
    }

    /** 무한 모드 단계별. 시작한 사람 대비 깬 사람, 깰 때까지 든 시간·힌트·다시 하기 */
    public List<Map<String, Object>> stages() {
        return jdbc.sql("""
                SELECT stage, max(par) AS par, count(DISTINCT player) AS started,
                       count(DISTINCT CASE WHEN kind = 'clear' THEN player END) AS cleared,
                       round(avg(CASE WHEN kind = 'clear' THEN secs END)) AS secs,
                       round(avg(CASE WHEN kind = 'clear' THEN hints END), 1) AS hints,
                       round(avg(CASE WHEN kind = 'clear' THEN retries END), 1) AS retries,
                       round(avg(CASE WHEN kind = 'clear' THEN undos END), 1) AS undos
                FROM jelly WHERE mode = 'run' GROUP BY stage ORDER BY stage""").query().listOfRows();
    }

    /** 날짜별: 한 사람, 처음 온 사람, 깬 판 */
    public List<Map<String, Object>> daily() {
        return jdbc.sql("""
                WITH f AS (SELECT player, date(min(at), 'localtime') AS d FROM jelly GROUP BY player)
                SELECT date(j.at, 'localtime') AS day, count(DISTINCT j.player) AS players,
                       (SELECT count(*) FROM f WHERE f.d = date(j.at, 'localtime')) AS new,
                       sum(j.kind = 'clear') AS clears, sum(j.kind = 'start') AS starts
                FROM jelly j GROUP BY day ORDER BY day""").query().listOfRows();
    }

    public List<Map<String, Object>> recent() {
        return jdbc.sql("""
                SELECT strftime('%m-%d %H:%M', at, 'localtime') AS at, substr(player, 1, 6) AS who, mode, stage, day,
                       kind, par, hints, retries, undos, secs
                FROM jelly ORDER BY id DESC LIMIT 50""").query().listOfRows();
    }

    /** 일일 도전 날짜별 */
    public List<Map<String, Object>> days() {
        return jdbc.sql("""
                SELECT day, max(par) AS par, count(DISTINCT player) AS started,
                       count(DISTINCT CASE WHEN kind = 'clear' THEN player END) AS cleared,
                       round(avg(CASE WHEN kind = 'clear' THEN secs END)) AS secs,
                       round(avg(CASE WHEN kind = 'clear' THEN hints END), 1) AS hints,
                       round(avg(CASE WHEN kind = 'clear' THEN retries END), 1) AS retries
                FROM jelly WHERE mode = 'day' GROUP BY day ORDER BY day DESC LIMIT 31""").query().listOfRows();
    }
}
