package com.zval.lineups

import com.zval.lineups.data.remote.ValorantApiParser
import com.zval.lineups.model.MapCallout
import com.zval.lineups.model.Side
import com.zval.lineups.model.SourceUrlSanitizer
import com.zval.lineups.model.ZipManifest
import com.zval.lineups.model.ZvalJson
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotAndUrlParserTest {
    @Test
    fun parsesAgentsFilteringNonPlayableNullAbilitiesAndSortingSlots() {
        val zhJson = """
            {
              "status": 200,
              "data": [
                {"uuid":"bad-ko","displayName":"K/O","isPlayableCharacter":false,"abilities":null},
                {
                  "uuid":"viper-1",
                  "displayName":"蝰蛇",
                  "displayIcon":"https://cdn/viper.png",
                  "isPlayableCharacter":true,
                  "abilities":[
                    {"slot":"Ultimate","displayName":"蝮蛇坑","displayIcon":"https://cdn/x.png"},
                    {"slot":"Passive","displayName":"毒素","displayIcon":null},
                    {"slot":"Ability2","displayName":"毒幕","displayIcon":"https://cdn/e.png"},
                    {"slot":"Ability1","displayName":"瘴云","displayIcon":"https://cdn/q.png"},
                    {"slot":"Grenade","displayName":"毒液","displayIcon":"https://cdn/c.png"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val enJson = """{"status":200,"data":[{"uuid":"viper-1","displayName":"Viper"}]}"""

        val (agents, abilities, _) = ValorantApiParser.parseAgents(zhJson, enJson, "/assets", 100L)
        assertEquals(1, agents.size)
        assertEquals("Viper", agents[0].englishName)
        val sorted = abilities.sortedBy { it.sortOrder }
        assertEquals(listOf("Grenade", "Ability1", "Ability2", "Ultimate", "GENERIC", "Passive"), sorted.map { it.slot })
        assertNull(sorted.last().iconLocalPath)
    }

    @Test
    fun parsesMapsWithAxisSwapAndFiltersZeroMultiplierDeadmatch() {
        val zhJson = """
            {
              "status": 200,
              "data": [
                {"uuid":"tdm","displayName":"商街","tacticalDescription":"死斗","displayIcon":"https://cdn/tdm.png","xMultiplier":0.0},
                {
                  "uuid":"ascent",
                  "displayName":"亚海悬城",
                  "tacticalDescription":"A/B部署区",
                  "displayIcon":"https://cdn/ascent.png",
                  "xMultiplier":0.00007,
                  "yMultiplier":-0.00007,
                  "xScalarToAdd":0.813895,
                  "yScalarToAdd":0.573242,
                  "callouts":[
                    {"regionName":"树木","superRegion":"ECalloutSuperRegion::A","superRegionName":"A区","location":{"x":3980.9062,"y":-5938.758}},
                    {"regionName":"大道","superRegion":"ECalloutSuperRegion::A","superRegionName":"A区","location":{"x":2000.0,"y":-4000.0}},
                    {"regionName":"大道","superRegion":"ECalloutSuperRegion::B","superRegionName":"B区","location":{"x":-2000.0,"y":-4000.0}}
                  ]
                }
              ]
            }
        """.trimIndent()
        val overrides = mapOf(
            "ascent" to mapOf(
                "ECalloutSuperRegion::A::大道" to "A大",
                "ECalloutSuperRegion::B::大道" to "B大",
            ),
        )
        val (maps, _) = ValorantApiParser.parseMaps(zhJson, null, overrides, "/assets", 100L)
        assertEquals(1, maps.size)
        val callouts = ZvalJson.decodeFromString(ListSerializer(MapCallout.serializer()), maps[0].calloutsJson)
        val tree = callouts.first { it.regionName == "树木" }
        assertEquals(0.398f, tree.normX, 1e-3f)
        assertEquals(0.295f, tree.normY, 1e-3f)
        assertEquals("A大", callouts.first { it.superRegion == "ECalloutSuperRegion::A" && it.regionName == "大道" }.displayLabel)
        assertEquals("B大", callouts.first { it.superRegion == "ECalloutSuperRegion::B" && it.regionName == "大道" }.displayLabel)
    }

    @Test
    fun toleratesUnknownJsonKeysAndExtractsCleanShareUrls() {
        val json = """{"schemaVersion":2,"unknownTopField":123,"lineups":[{"uuid":"u1","side":"UNKNOWN_ENUM","futureField":true}]}"""
        val manifest = ZvalJson.decodeFromString(ZipManifest.serializer(), json)
        assertEquals(2, manifest.schemaVersion)
        assertEquals(Side.ANY, manifest.lineups[0].side)

        val biliShare = "【无畏契约亚海悬城蝰蛇全图教学】 https://b23.tv/AbCd123，快来看看！"
        assertEquals("https://b23.tv/AbCd123", SourceUrlSanitizer.extractCleanUrl(biliShare))
        assertNull(SourceUrlSanitizer.extractCleanUrl("纯文字没有链接"))
        assertTrue(SourceUrlSanitizer.extractCleanUrl("https://www.bilibili.com/video/BV1xx")!!.startsWith("https://"))
    }
}
