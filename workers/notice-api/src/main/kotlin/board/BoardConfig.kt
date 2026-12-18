package board

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.charset.Charset

@Serializable
data class BoardConfig(val boards: List<Board>, val departmentsWithoutBoard: List<DepartmentWithoutBoard> = emptyList()) {
    fun board(boardId: String): Board = boards.single { it.boardId == boardId }

    fun validate(): List<String> = buildList {
        val byId = boards.groupBy { it.boardId }
        byId.filterValues { it.size > 1 }.keys.forEach { add("boardId 중복: $it") }
        addAll(departmentErrors(byId))
        boards.forEach { board ->
            addAll(board.topicErrors())
            if (!Charset.isSupported(board.charset)) add("${board.boardId}: 지원하지 않는 charset ${board.charset}")
            val interval = runCatching { board.pollInterval }.getOrNull()
            if (interval == null || interval < Board.MIN_POLL_INTERVAL) {
                add("${board.boardId}: 조회 주기는 ${Board.MIN_POLL_INTERVAL} 이상의 기간이어야 합니다: ${board.pollIntervalText}")
            }
            board.college?.let { id ->
                val college = byId[id]?.first()
                when {
                    college == null -> add("${board.boardId}: college ${id}이 없습니다")
                    college.kind != BoardKind.COLLEGE -> add("${board.boardId}: college ${id}는 단과대 게시판이 아닙니다")
                }
            }
            board.excludeIdsFrom.forEach { id ->
                val target = byId[id]?.first()
                when {
                    target == null -> add("${board.boardId}: excludeIdsFrom ${id}이 없습니다")

                    target.kind != BoardKind.DEPARTMENT || target.type != board.type ->
                        add("${board.boardId}: excludeIdsFrom ${id}는 같은 유형(${board.type.configName})의 학과 게시판이 아닙니다")

                    runCatching { target.pollInterval != board.pollInterval }.getOrDefault(false) ->
                        add("${board.boardId}: excludeIdsFrom ${id}와 조회 주기가 다릅니다")
                }
            }
        }
    }

    private fun departmentErrors(byId: Map<String, List<Board>>): List<String> = buildList {
        boards.filter { it.departments.isNotEmpty() && it.kind != BoardKind.DEPARTMENT }
            .forEach { add("${it.boardId}: 학과 이름은 학과 게시판에만 둡니다") }
        departmentsWithoutBoard.forEach { department ->
            department.college?.let { id ->
                val college = byId[id]?.first()
                when {
                    college == null -> add("${department.name}: college ${id}이 없습니다")
                    college.kind != BoardKind.COLLEGE -> add("${department.name}: college ${id}는 단과대 게시판이 아닙니다")
                }
            }
        }
        val names = boards.flatMap { it.departmentNames } + departmentsWithoutBoard.map { it.name }
        if (names.any { it.isBlank() }) add("학과 이름이 비어 있습니다")
        names.groupBy { it }.filterValues { it.size > 1 }.keys.forEach { add("학과 중복: $it") }
    }

    private fun Board.topicErrors(): List<String> = buildList {
        if (kind == BoardKind.MAIN) {
            if (topic != null) add("$boardId: 전체 공지는 카테고리 토픽만 씁니다")
            if (categories.isEmpty()) add("$boardId: 전체 공지 카테고리가 없습니다")
            categories.forEach {
                if (it.topic != "notice-$boardId-${it.key}" || !TOPIC.matches(it.topic)) {
                    add("$boardId: ${it.name} 카테고리 토픽은 notice-$boardId-${it.key} 형식이어야 합니다: ${it.topic}")
                }
            }
            listOf(categories.map { it.name }, categories.map { it.key }, categories.map { it.srCategoryId }).forEach { values ->
                values.groupBy { it }.filterValues { it.size > 1 }.keys.forEach { add("$boardId: 카테고리 중복: $it") }
            }
        } else {
            if (topic != "notice-$boardId" || !TOPIC.matches(topic)) add("$boardId: 토픽은 notice-$boardId 형식이어야 합니다: $topic")
            if (categories.isNotEmpty()) add("$boardId: 카테고리는 전체 공지에만 둡니다")
        }
    }

    companion object {
        private val TOPIC = Regex("""notice-[a-z0-9-]+""")
        private val json = Json

        fun load(text: String): BoardConfig {
            val config = json.decodeFromString<BoardConfig>(text)
            val errors = config.validate()
            require(errors.isEmpty()) { "boards.json 오류:\n" + errors.joinToString("\n") }
            return config
        }
    }
}
