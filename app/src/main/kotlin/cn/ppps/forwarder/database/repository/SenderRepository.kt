package cn.ppps.forwarder.database.repository

import androidx.annotation.WorkerThread
import androidx.sqlite.db.SimpleSQLiteQuery
import cn.ppps.forwarder.database.dao.SenderDao
import cn.ppps.forwarder.database.entity.Sender
import cn.ppps.forwarder.utils.isSupportedSenderType
import io.reactivex.Single
import kotlinx.coroutines.flow.Flow

class SenderRepository(private val senderDao: SenderDao) {

    private var listener: Listener? = null

    @WorkerThread
    fun insert(sender: Sender) = senderDao.insert(sender)

    @WorkerThread
    fun delete(id: Long) {
        listener?.onDelete(id)
        senderDao.delete(id)
    }

    fun deleteAll() = senderDao.deleteAll()

    fun update(sender: Sender) = senderDao.update(sender)

    fun updateStatusByIds(ids: List<Long>, status: Int) = senderDao.updateStatusByIds(ids, status)

    fun get(id: Long) = senderDao.get(id)

    fun getOne(id: Long) = senderDao.getOne(id)

    fun getByIds(ids: List<Long>, _instr: String): List<Sender> {
        val senders = senderDao.getByIds(ids)
        // 按完整 ID 的顺序排序；字符串 indexOf 会把 1 匹配到 11 的前缀，
        // 从而在规则中引用多个通道时改变发送顺序。
        return orderByIds(senders, ids)
    }

    internal companion object {
        /**
         * Orders the DAO result by the exact ID sequence supplied by the rule.
         * Unknown/duplicate IDs do not manufacture rows: Room returns each
         * matching Sender at most once, and the first occurrence wins ordering.
         */
        fun orderByIds(senders: List<Sender>, ids: List<Long>): List<Sender> {
            val order = orderIds(ids)
            return senders.sortedBy { order[it.id] ?: Int.MAX_VALUE }
        }

        fun orderIds(ids: List<Long>): Map<Long, Int> {
            val order = HashMap<Long, Int>()
            ids.forEachIndexed { index, id ->
                if (!order.containsKey(id)) order[id] = index
            }
            return order
        }
    }

    fun getAllNonCache(): List<Sender> {
        val query = SimpleSQLiteQuery("SELECT * FROM Sender ORDER BY id ASC")
        return senderDao.getAllRaw(query).filter { isSupportedSenderType(it.type) }
    }

    fun getAll(): Single<List<Sender>> = senderDao.getAll().map { list -> list.filter { isSupportedSenderType(it.type) } }

    val count: Flow<Long> = senderDao.getOnCount()

}
