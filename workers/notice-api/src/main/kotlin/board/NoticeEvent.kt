package board

enum class NoticeEvent(val key: String) {
    NEW("new"),
    UPDATED("updated"),
    ;

    companion object {
        fun of(key: String): NoticeEvent = entries.single { it.key == key }
    }
}

// 목록에 수정일이 있는 게시판은 전체 공지뿐이라 수정 알림은 전체 공지만 보낸다(2026-12-16 결정).
val Board.detectsUpdates: Boolean get() = type == BoardType.KW_MAIN
