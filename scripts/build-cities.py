#!/usr/bin/env python3
"""Builds app/src/main/resources/mashhad-cities.txt, the offline list of countries and cities.

Cities: Natural Earth 10m populated places (public domain), with its Arabic names.
Country names: Unicode CLDR through Babel. Time zones: looked up from the coordinates.

    pip install babel timezonefinder
    python3 scripts/build-cities.py ne_10m_populated_places.geojson zone.tab

zone.tab is the one from tz release 2017b. Android 8 boxes ship that list, so every zone written
here has to exist in it.
"""
import json
import re
import sys
import unicodedata
from collections import defaultdict
from pathlib import Path

from babel import Locale
from timezonefinder import TimezoneFinder

PER_COUNTRY = 60

# Kept word for word: these ids are saved on devices that already chose a city.
FIRST = """
sa السعودية|makkah مكة 21.4225 39.8262 Asia/Riyadh|madinah المدينة 24.4672 39.6112 Asia/Riyadh|riyadh الرياض 24.7136 46.6753 Asia/Riyadh|jeddah جدة 21.5433 39.1728 Asia/Riyadh|dammam الدمام 26.4207 50.0888 Asia/Riyadh
eg مصر|cairo القاهرة 30.0444 31.2357 Africa/Cairo|alexandria الإسكندرية 31.2001 29.9187 Africa/Cairo
sy سوريا|damascus دمشق 33.5138 36.2765 Asia/Damascus|aleppo حلب 36.2021 37.1343 Asia/Damascus
lb لبنان|beirut بيروت 33.8938 35.5018 Asia/Beirut
jo الأردن|amman عمّان 31.9454 35.9284 Asia/Amman
ps فلسطين|jerusalem القدس 31.7683 35.2137 Asia/Jerusalem
iq العراق|baghdad بغداد 33.3152 44.3661 Asia/Baghdad
ye اليمن|sanaa صنعاء 15.3694 44.1910 Asia/Aden
ae الإمارات|dubai دبي 25.2048 55.2708 Asia/Dubai
qa قطر|doha الدوحة 25.2854 51.5310 Asia/Qatar
kw الكويت|kuwait الكويت 29.3759 47.9774 Asia/Kuwait
bh البحرين|manama المنامة 26.2235 50.5876 Asia/Bahrain
om عُمان|muscat مسقط 23.5880 58.3829 Asia/Muscat
sd السودان|khartoum الخرطوم 15.5007 32.5599 Africa/Khartoum
ly ليبيا|tripoli طرابلس 32.8872 13.1913 Africa/Tripoli
tn تونس|tunis تونس 36.8065 10.1815 Africa/Tunis
dz الجزائر|algiers الجزائر 36.7538 3.0588 Africa/Algiers
ma المغرب|rabat الرباط 34.0209 -6.8416 Africa/Casablanca
mr موريتانيا|nouakchott نواكشوط 18.0735 -15.9582 Africa/Nouakchott
so الصومال|mogadishu مقديشو 2.0469 45.3182 Africa/Mogadishu
dj جيبوتي|djibouti جيبوتي 11.5721 43.1456 Africa/Djibouti
km جزر_القمر|moroni موروني -11.7022 43.2551 Indian/Comoro
tr تركيا|istanbul إسطنبول 41.0082 28.9784 Europe/Istanbul
de ألمانيا|berlin برلين 52.5200 13.4050 Europe/Berlin
"""

# Same clock today, under a name an Android 8 box knows.
OLD_ZONE = {
    "Europe/Kyiv": "Europe/Kiev",
    "America/Nuuk": "America/Godthab",
    "America/Ciudad_Juarez": "America/Denver",
    "America/Coyhaique": "America/Punta_Arenas",
    "Pacific/Kanton": "Pacific/Enderbury",
    "Asia/Qostanay": "Asia/Qyzylorda",
}
SHORT = {"hk": "هونغ كونغ", "mo": "ماكاو"}
NO_ISO = {"Kosovo": "xk", "Somaliland": "so", "Northern Cyprus": "cy"}


def clean(name):
    name = unicodedata.normalize("NFC", name)
    name = re.sub(r"[\u064b-\u0652\u0640\u200e\u200f]", "", name)
    name = re.sub(r"\s*[(（].*?[)）]", "", name)
    return re.sub("^محافظة ", "", re.split(r"\s*[,،]\s*", name)[0].strip())


def slug(name):
    name = unicodedata.normalize("NFKD", name).encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9]+", "-", name).strip("-")


def sort_key(name):
    return re.sub("[أإآ]", "ا", name)


def same(a, b):
    """The same town listed twice, also when one name is longer: مكة and مكة المكرمة."""
    x, y = sort_key(a["name"].replace("ّ", "")), sort_key(b["name"].replace("ّ", ""))
    return abs(a["lat"] - b["lat"]) < 0.25 and abs(a["lon"] - b["lon"]) < 0.25 and (x in y or y in x)


def main(places, zone_tab, out):
    known = {l.split("\t")[2].strip() for l in open(zone_tab, encoding="utf-8") if l[0] != "#"} | set(OLD_ZONE.values())
    finder = TimezoneFinder()
    names = Locale("ar").territories
    first, order, cities = {}, [], defaultdict(list)
    for line in FIRST.strip().splitlines():
        head, *rest = line.split("|")
        cc, title = head.split(" ")
        first[cc] = title.replace("_", " ")
        order.append(cc)
        for item in rest:
            cid, name, lat, lon, zone = item.split(" ")
            cities[cc].append(dict(id=cid, name=name, lat=float(lat), lon=float(lon), zone=zone))
    kept = [c for group in cities.values() for c in group]

    rows = sorted((f["properties"] for f in json.load(open(places, encoding="utf-8"))["features"]), key=lambda p: -p["POP_MAX"])
    found = defaultdict(list)
    for p in rows:
        cc = p["ISO_A2"].lower() if re.fullmatch("[A-Z]{2}", p["ISO_A2"] or "") else NO_ISO.get(p["ADM0NAME"])
        name = clean(p["NAME_AR"] or "")
        if not cc or cc == "aq" or not re.search("[\u0621-\u064a]", name):
            continue
        lat, lon = round(p["LATITUDE"], 4), round(p["LONGITUDE"], 4)
        zone = finder.timezone_at(lat=lat, lng=lon)
        zone = OLD_ZONE.get(zone, zone)
        if zone not in known:
            zone = p["TIMEZONE"]
        if zone not in known:
            print("no zone, skipped:", cc, p["NAME"], zone, file=sys.stderr)
            continue
        city = dict(id=f"{cc}-{slug(p['NAME'])}", name=name, lat=lat, lon=lon, zone=zone, area=p["ADM1NAME"] or "")
        # The hand-kept entry wins, whichever country the data set files the city under.
        if any(same(city, k) for k in kept + found[cc]):
            continue
        found[cc].append(city)

    for cc, group in found.items():
        room = PER_COUNTRY - len(cities[cc])
        zones, chosen = {c["zone"] for c in cities[cc]}, []
        for c in group:  # biggest first, and at least one city in every time zone
            if c["zone"] not in zones or len(chosen) < room:
                chosen.append(c)
                zones.add(c["zone"])
        cities[cc] += chosen

    rest = sorted((cc for cc in cities if cc not in first), key=lambda cc: sort_key(names.get(cc.upper(), cc)))
    lines, ids = [], set()
    for cc in order + rest:
        title = first.get(cc) or SHORT.get(cc) or names[cc.upper()]
        lines.append(f"={cc}\t{title}")
        titles = [c["name"] for c in cities[cc]]
        for c in cities[cc]:
            if c["id"] in ids:
                c["id"] += "-" + slug(c["area"])
            if c["id"] in ids:
                continue
            ids.add(c["id"])
            label = c["name"] if titles.count(c["name"]) == 1 or not c.get("area") else f"{c['name']} ({c['area']})"
            lines.append(f"{c['id']}\t{label}\t{c['lat']:g}\t{c['lon']:g}\t{c['zone']}")
    Path(out).write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(len(order + rest), "countries,", len(ids), "cities,", Path(out).stat().st_size, "bytes")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], Path(__file__).resolve().parent.parent / "app/src/main/resources/mashhad-cities.txt")
