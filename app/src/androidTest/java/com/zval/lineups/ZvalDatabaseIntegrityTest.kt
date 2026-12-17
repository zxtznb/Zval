package com.zval.lineups

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.AgentEntity
import com.zval.lineups.data.db.CustomTagEntity
import com.zval.lineups.data.db.LineupEntity
import com.zval.lineups.data.db.MapEntity
import com.zval.lineups.data.db.ZvalDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ZvalDatabaseIntegrityTest {
    private lateinit var db: ZvalDatabase

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, ZvalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun upsertSnapshotRefreshNeverCascadesUserLineupsAndAllowsUnknownAgentUuid() = runTest {
        db.agentDao().upsertAll(listOf(AgentEntity("agent-viper", "蝰蛇", "Viper", "", 1L)))
        db.abilityDao().upsertAll(listOf(AbilityEntity("agent-viper_Ability2", "agent-viper", "Ability2", 2, "E", "毒幕", null)))
        db.mapDao().upsertAll(listOf(MapEntity("map-ascent", "亚海悬城", "Ascent", "", "[]", 1L)))

        val existing = LineupEntity(
            uuid = "lu-1",
            mapUuid = "map-ascent",
            agentUuid = "agent-viper",
            abilityId = "agent-viper_Ability2",
            side = "ATTACK",
        )
        // Lineup referencing a future agent not yet in local DB must insert cleanly (logical FK)
        val futureAgentLineup = LineupEntity(
            uuid = "lu-future",
            mapUuid = "map-ascent",
            agentUuid = "agent-brand-new-999",
            abilityId = "agent-brand-new-999_Ability1",
            side = "ANY",
        )
        db.lineupDao().upsertAll(listOf(existing, futureAgentLineup))

        // Re-upsert refreshed game data
        db.agentDao().upsertAll(listOf(AgentEntity("agent-viper", "蝰蛇(更新)", "Viper", "", 2L)))
        db.mapDao().upsertAll(listOf(MapEntity("map-ascent", "亚海悬城", "Ascent", "", "[]", 2L)))

        assertEquals(2, db.lineupDao().count())

        // ATTACK filter must include side = 'ANY' generic lineups
        val attackVisible = db.lineupDao().observeFiltered("map-ascent", null, "ATTACK", null, null).first()
        assertEquals(2, attackVisible.size)

        // custom_tags unique index deduplicates identical (category, label)
        db.customTagDao().insertAllIgnore(
            listOf(
                CustomTagEntity(category = "ACTION", label = "跳投"),
                CustomTagEntity(category = "ACTION", label = "跳投"),
            ),
        )
        assertEquals(1, db.customTagDao().getByCategory("ACTION").size)
    }
}
