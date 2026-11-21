package com.example.data

import com.example.data.local.CommandDao
import com.example.data.local.TopologyMapEntity
import com.example.data.local.TopologyStorage
import kotlinx.coroutines.flow.Flow

class TopologyRepository(
    private val dao: CommandDao
) {
    fun observeAllTopologyMaps(): Flow<List<TopologyMapEntity>> = dao.observeAllTopologyMaps()

    suspend fun getAllTopologyMapsOnce(): List<TopologyMapEntity> = dao.getAllTopologyMapsOnce()

    suspend fun getTopologyMapById(id: String): TopologyMapEntity? = dao.getTopologyMapById(id)

    suspend fun upsertTopologyMap(topology: TopologyMapEntity) {
        dao.upsertTopologyMap(topology)
    }

    suspend fun deleteTopologyMapAndFile(topologyId: String) {
        val existing = dao.getTopologyMapById(topologyId)
        dao.deleteTopologyMapById(topologyId)
        if (existing != null) {
            TopologyStorage.deleteFileSafely(existing.filePath)
        }
    }
}
