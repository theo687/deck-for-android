package de.theo687.deck.data.local

import androidx.room.Dao
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Flache Zeile für die Aufgaben-Ansicht (Karte + Stapel + Board). */
data class TaskRow(
    val cardId: Long,
    val title: String,
    val dueEpochDay: Long?,
    val boardId: Long,
    val boardTitle: String,
    val boardColor: String?,
    val stackTitle: String,
    val done: Boolean,
)

/** Offene (nicht erledigte) Karten je Board für die Boards-Liste. */
data class BoardStat(val boardId: Long, val open: Int)

@Dao
abstract class DeckDao {
    @Query("SELECT boardId AS boardId, COUNT(*) AS open FROM cards WHERE done = 0 GROUP BY boardId")
    abstract fun observeBoardStats(): Flow<List<BoardStat>>

    @Query("SELECT * FROM boards ORDER BY title COLLATE NOCASE")
    abstract fun observeBoards(): Flow<List<BoardEntity>>

    @Query(
        """SELECT c.id AS cardId, c.title AS title, c.dueEpochDay AS dueEpochDay,
                  b.id AS boardId, b.title AS boardTitle, b.color AS boardColor, s.title AS stackTitle, c.done AS done
           FROM cards c JOIN stacks s ON s.id = c.stackId JOIN boards b ON b.id = c.boardId
           ORDER BY c.dueEpochDay IS NULL, c.dueEpochDay, c.title COLLATE NOCASE""",
    )
    abstract fun observeTaskRows(): Flow<List<TaskRow>>

    @Query(
        """SELECT c.id AS cardId, c.title AS title, c.dueEpochDay AS dueEpochDay,
                  b.id AS boardId, b.title AS boardTitle, b.color AS boardColor, s.title AS stackTitle, c.done AS done
           FROM cards c JOIN stacks s ON s.id = c.stackId JOIN boards b ON b.id = c.boardId
           ORDER BY c.dueEpochDay IS NULL, c.dueEpochDay, c.title COLLATE NOCASE""",
    )
    abstract suspend fun taskRowsOnce(): List<TaskRow>

    @Query("SELECT * FROM card_assignees")
    abstract fun observeAssignees(): Flow<List<CardAssigneeEntity>>

    @Query("SELECT * FROM stacks WHERE boardId = :boardId ORDER BY position")
    abstract fun observeStacks(boardId: Long): Flow<List<StackEntity>>

    @Query("SELECT * FROM cards WHERE boardId = :boardId ORDER BY position")
    abstract fun observeBoardCards(boardId: Long): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE id = :id")
    abstract fun observeCard(id: Long): Flow<CardEntity?>

    @Query("SELECT * FROM cards WHERE id = :id") abstract suspend fun card(id: Long): CardEntity?
    @Query("SELECT * FROM stacks WHERE id = :id") abstract suspend fun stack(id: Long): StackEntity?
    @Query("SELECT * FROM stacks WHERE boardId = :boardId ORDER BY position") abstract suspend fun stacks(boardId: Long): List<StackEntity>
    @Query("SELECT COALESCE(MAX(position), 0) FROM cards WHERE stackId = :stackId") abstract suspend fun maxPosition(stackId: Long): Int

    @Query("SELECT * FROM cards WHERE stackId = :stackId ORDER BY position, id") abstract suspend fun cardsInStack(stackId: Long): List<CardEntity>
    @Query("UPDATE cards SET position = :position WHERE id = :id") abstract suspend fun setPosition(id: Long, position: Int)

    @Query("UPDATE cards SET stackId = :stackId, position = :position, done = :done WHERE id = :id")
    abstract suspend fun moveLocal(id: Long, stackId: Long, position: Int, done: Boolean)

    @Query("UPDATE cards SET title = :title, description = :description, dueEpochDay = :due WHERE id = :id")
    abstract suspend fun updateLocal(id: Long, title: String, description: String, due: Long?)

    @Query("DELETE FROM cards WHERE id = :id") abstract suspend fun deleteCard(id: Long)
    @Query("DELETE FROM card_assignees WHERE cardId = :cardId") abstract suspend fun deleteAssignees(cardId: Long)
    @Query("UPDATE cards SET labels = :labels WHERE id = :id") abstract suspend fun setCardLabels(id: Long, labels: String)
    @Query("DELETE FROM card_assignees WHERE cardId = :cardId AND uid = :uid") abstract suspend fun deleteAssignee(cardId: Long, uid: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertBoards(items: List<BoardEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertStacks(items: List<StackEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertCards(items: List<CardEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertAssignees(items: List<CardAssigneeEntity>)

    @Query("DELETE FROM boards") abstract suspend fun clearBoards()
    @Query("DELETE FROM stacks") abstract suspend fun clearStacks()
    @Query("DELETE FROM cards") abstract suspend fun clearCards()
    @Query("DELETE FROM card_assignees") abstract suspend fun clearAssignees()

    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun setPrev(item: PrevStackEntity)
    @Query("SELECT stackId FROM prev_stacks WHERE cardId = :cardId") abstract suspend fun prev(cardId: Long): Long?

    @Insert abstract suspend fun insertOp(op: PendingOp): Long
    @Query("SELECT * FROM pending_ops ORDER BY id") abstract suspend fun ops(): List<PendingOp>
    @Query("DELETE FROM pending_ops WHERE id = :id") abstract suspend fun deleteOp(id: Long)
    @Query("SELECT COUNT(*) FROM pending_ops") abstract fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM boards") abstract suspend fun allBoards(): List<BoardEntity>
    @Query("SELECT * FROM stacks") abstract suspend fun allStacks(): List<StackEntity>
    @Query("SELECT * FROM cards") abstract suspend fun allCards(): List<CardEntity>
    @Query("SELECT * FROM card_assignees") abstract suspend fun allAssignees(): List<CardAssigneeEntity>

    @Insert abstract suspend fun insertEvents(items: List<ChangeEventEntity>)
    @Query("SELECT * FROM change_events ORDER BY createdAt DESC, id DESC LIMIT 200") abstract fun observeEvents(): Flow<List<ChangeEventEntity>>
    @Query("SELECT COUNT(*) FROM change_events WHERE isRead = 0") abstract fun observeUnreadEvents(): Flow<Int>
    @Query("UPDATE change_events SET isRead = 1 WHERE isRead = 0") abstract suspend fun markEventsRead()
    @Query("DELETE FROM change_events WHERE id NOT IN (SELECT id FROM change_events ORDER BY createdAt DESC, id DESC LIMIT 200)") abstract suspend fun trimEvents()
    @Query("DELETE FROM change_events") abstract suspend fun clearEvents()
    @Query("DELETE FROM prev_stacks") abstract suspend fun clearPrevStacks()
    @Query("DELETE FROM pending_ops") abstract suspend fun clearOps()

    /** Leert alle Tabellen (Abmelden); ersetzt das nur auf Android verfügbare clearAllTables(). */
    @Transaction
    open suspend fun clearEverything() {
        clearAssignees(); clearCards(); clearStacks(); clearBoards()
        clearPrevStacks(); clearOps(); clearEvents()
    }

    /** Ersetzt den Server-Bestand atomar; die Offline-Warteschlange bleibt unberührt. */
    @Transaction
    open suspend fun replaceAll(
        boards: List<BoardEntity>,
        stacks: List<StackEntity>,
        cards: List<CardEntity>,
        assignees: List<CardAssigneeEntity>,
    ) {
        clearAssignees(); clearCards(); clearStacks(); clearBoards()
        insertBoards(boards); insertStacks(stacks); insertCards(cards); insertAssignees(assignees)
    }
}

@Database(
    entities = [
        BoardEntity::class, StackEntity::class, CardEntity::class, CardAssigneeEntity::class,
        PrevStackEntity::class, PendingOp::class, ChangeEventEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
@ConstructedBy(DeckDatabaseConstructor::class)
abstract class DeckDatabase : RoomDatabase() {
    abstract fun dao(): DeckDao
}

// Room (KSP) erzeugt die plattformspezifischen actual-Implementierungen.
@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object DeckDatabaseConstructor : RoomDatabaseConstructor<DeckDatabase> {
    override fun initialize(): DeckDatabase
}
