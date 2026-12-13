package board.parser

import board.Notice

// 같은 글이 고정 공지와 일반 목록에 함께 나오면 일반 글로 본다. 페이지 넘김은 일반 글로 멈출 곳을 정하기 때문이다.
internal fun List<Notice>.mergeDuplicates(): List<Notice> =
    groupBy { it.id }.values.map { same -> same.first().copy(isPinned = same.all { it.isPinned }) }
