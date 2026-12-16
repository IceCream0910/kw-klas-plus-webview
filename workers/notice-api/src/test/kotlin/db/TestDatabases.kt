package db

import java.nio.file.Files

fun tempDatabase(): Database {
    val dir = Files.createTempDirectory("notice-db-test")
    dir.toFile().deleteOnExit()
    return Database.open(dir.resolve("notice.db"))
}
