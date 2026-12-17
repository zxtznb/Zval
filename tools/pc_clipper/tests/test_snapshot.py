import json
from pathlib import Path

from scripts.fetch_valorant_assets import parse_agents, parse_maps, project_callout


def test_parse_agents_filters_non_playable_preserves_passive_and_sorts_slots():
    zh_sample = [
        {
            "uuid": "773f0c78-non-playable",
            "displayName": "K/O",
            "isPlayableCharacter": False,
            "abilities": None,
        },
        {
            "uuid": "viper-uuid",
            "displayName": "蝰蛇",
            "displayIcon": "https://example.com/viper.png",
            "isPlayableCharacter": True,
            "abilities": [
                {"slot": "Ability2", "displayName": "毒幕", "displayIcon": "https://example.com/e.png"},
                {"slot": "Passive", "displayName": "毒素", "displayIcon": None},
                {"slot": "Ultimate", "displayName": "蝮蛇坑", "displayIcon": "https://example.com/x.png"},
                {"slot": "Ability1", "displayName": "瘴云", "displayIcon": "https://example.com/q.png"},
                {"slot": "Grenade", "displayName": "毒液", "displayIcon": "https://example.com/c.png"},
            ],
        },
    ]
    en_sample = [{"uuid": "viper-uuid", "displayName": "Viper"}]

    agents, img_jobs = parse_agents(zh_sample, en_sample)
    assert len(agents) == 1
    viper = agents[0]
    assert viper["englishName"] == "Viper"
    slots = [a["slot"] for a in viper["abilities"]]
    assert slots == ["Grenade", "Ability1", "Ability2", "Ultimate", "GENERIC", "Passive"]
    assert [a["keyHint"] for a in viper["abilities"][:4]] == ["C", "Q", "E", "X"]
    passive = viper["abilities"][-1]
    assert passive["iconRelPath"] is None
    generic = viper["abilities"][4]
    assert generic["id"] == "viper-uuid_GENERIC"
    # 1 agent icon + 4 active ability icons (Passive & GENERIC have None)
    assert len(img_jobs) == 5


def test_parse_maps_filters_non_tactical_and_applies_composite_overrides():
    ascent_uuid = "7eaecc1b-4337-bbf6-6ab9-04b8f06b3319"
    zh_maps = [
        {
            "uuid": "range-no-icon",
            "displayName": "靶场",
            "tacticalDescription": None,
            "displayIcon": None,
            "xMultiplier": 0,
            "yMultiplier": 0,
            "xScalarToAdd": 0,
            "yScalarToAdd": 0,
        },
        {
            "uuid": "tdm-zero-mult",
            "displayName": "商街",
            "tacticalDescription": "团队死斗",
            "displayIcon": "https://example.com/tdm.png",
            "xMultiplier": 0.0,
            "yMultiplier": 0.0,
            "xScalarToAdd": 0.0,
            "yScalarToAdd": 0.0,
        },
        {
            "uuid": ascent_uuid,
            "displayName": "亚海悬城",
            "tacticalDescription": "A/B部署区",
            "displayIcon": "https://example.com/ascent.png",
            "xMultiplier": 7e-5,
            "yMultiplier": -7e-5,
            "xScalarToAdd": 0.813895,
            "yScalarToAdd": 0.573242,
            "callouts": [
                {
                    "regionName": "树木",
                    "superRegion": "ECalloutSuperRegion::A",
                    "superRegionName": "A区",
                    "location": {"x": 3980.9062, "y": -5938.758, "z": 0},
                },
                {
                    "regionName": "大道",
                    "superRegion": "ECalloutSuperRegion::A",
                    "superRegionName": "A区",
                    "location": {"x": 2000.0, "y": -4000.0, "z": 0},
                },
                {
                    "regionName": "大道",
                    "superRegion": "ECalloutSuperRegion::B",
                    "superRegionName": "B区",
                    "location": {"x": -2000.0, "y": -4000.0, "z": 0},
                },
                {
                    "regionName": "部署区",
                    "superRegion": "ECalloutSuperRegion::A",
                    "superRegionName": "A区",
                    "location": {"x": 5000.0, "y": -5000.0, "z": 0},
                },
            ],
        },
    ]
    overrides = {
        ascent_uuid: {
            "ECalloutSuperRegion::A::大道": "A大",
            "ECalloutSuperRegion::B::大道": "B大",
            "ECalloutSuperRegion::A::部署区": "A包点",
        }
    }

    maps, img_jobs = parse_maps(zh_maps, [{"uuid": ascent_uuid, "displayName": "Ascent"}], overrides)
    assert len(maps) == 1
    assert len(img_jobs) == 1
    ascent = maps[0]
    assert ascent["englishName"] == "Ascent"
    by_key = {(c["superRegion"], c["regionName"]): c for c in ascent["callouts"]}

    tree = by_key[("ECalloutSuperRegion::A", "树木")]
    assert abs(tree["normX"] - 0.398) < 1e-3
    assert abs(tree["normY"] - 0.295) < 1e-3
    assert tree["isSiteAnchor"] is False

    assert by_key[("ECalloutSuperRegion::A", "大道")]["displayLabel"] == "A大"
    assert by_key[("ECalloutSuperRegion::B", "大道")]["displayLabel"] == "B大"
    site_a = by_key[("ECalloutSuperRegion::A", "部署区")]
    assert site_a["displayLabel"] == "A包点"
    assert site_a["isSiteAnchor"] is True

    for c in ascent["callouts"]:
        assert 0.0 <= c["normX"] <= 1.0
        assert 0.0 <= c["normY"] <= 1.0


def test_real_callout_overrides_file_is_valid_json():
    p = Path("shared/callout_overrides.json")
    data = json.loads(p.read_text(encoding="utf-8"))
    assert isinstance(data, dict)
    nx, ny = project_callout({"x": 3980.9062, "y": -5938.758}, 7e-5, -7e-5, 0.813895, 0.573242)
    assert abs(nx - 0.398) < 1e-3 and abs(ny - 0.295) < 1e-3
