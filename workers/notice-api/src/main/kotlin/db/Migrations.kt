package db

// 마이그레이션은 앞으로만 간다. 배포한 항목은 고치지 않고 새 항목을 뒤에 더한다.
object Migrations {
    val all: List<List<String>> = listOf(
        listOf(
            """
            CREATE TABLE boards (
                board_id TEXT PRIMARY KEY,
                next_poll_at INTEGER,
                consecutive_failures INTEGER NOT NULL DEFAULT 0,
                failure_alerted INTEGER NOT NULL DEFAULT 0,
                baseline_at INTEGER,
                backfill_cursor TEXT,
                last_success_at INTEGER
            )
            """,
            """
            CREATE TABLE notices (
                board_id TEXT NOT NULL,
                notice_id TEXT NOT NULL,
                title TEXT NOT NULL,
                url TEXT NOT NULL,
                category TEXT,
                author TEXT,
                posted_at TEXT NOT NULL,
                modified_at TEXT,
                has_attachment INTEGER,
                views INTEGER,
                is_pinned INTEGER NOT NULL,
                first_seen_at INTEGER NOT NULL,
                last_seen_at INTEGER NOT NULL,
                sort_date TEXT GENERATED ALWAYS AS (coalesce(modified_at, posted_at)) VIRTUAL,
                PRIMARY KEY (board_id, notice_id)
            )
            """,
            "CREATE INDEX notices_board_sort ON notices (board_id, sort_date DESC, posted_at DESC, notice_id DESC)",
            "CREATE INDEX notices_category_sort ON notices (category, sort_date DESC, posted_at DESC, notice_id DESC)",
            """
            CREATE TABLE outbox (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                board_id TEXT NOT NULL,
                notice_id TEXT NOT NULL,
                event TEXT NOT NULL,
                keyword TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                attempts INTEGER NOT NULL DEFAULT 0,
                last_error TEXT,
                UNIQUE (board_id, notice_id, event, keyword)
            )
            """,
            """
            CREATE TABLE daily_stats (
                board_id TEXT PRIMARY KEY,
                successes INTEGER NOT NULL DEFAULT 0,
                failures INTEGER NOT NULL DEFAULT 0,
                sent_new INTEGER NOT NULL DEFAULT 0,
                sent_updated INTEGER NOT NULL DEFAULT 0,
                sent_keyword INTEGER NOT NULL DEFAULT 0
            )
            """,
            "CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)",
            "CREATE TABLE keywords (keyword TEXT PRIMARY KEY, last_registered_at INTEGER NOT NULL)",
        ),
    )
}
