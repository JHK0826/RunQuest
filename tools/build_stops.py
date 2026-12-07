#!/usr/bin/env python3
"""
OpenStreetMap 추출 파일(.osm.pbf / .osm)에서 거점을 뽑아 앱에 넣을 데이터 파일을 만든다.

    python3 tools/build_stops.py south-korea-latest.osm.pbf app/src/main/assets/stops_kr.bin [--date 2026-12-07]

- 거점 종류·우선순위·이름 규칙은 앱의 BundledStops(=예전 Overpass 쿼리)와 같다.
  공원(이름 있는 곳), 기념물·기념비, 조형물(공공미술), 도서관, 전망대, 박물관, 분수. 출입 제한(access=private/no)은 뺀다.
- 면(공원·건물)은 외곽선의 경계 상자로 중심·방문 반경(짧은 변의 절반, 40~120 m)을 정한다.
- 결과 파일 형식은 BundledStops.kt 주석에 있다 (gzip, 빅 엔디언).
- 데이터는 OpenStreetMap(© OpenStreetMap contributors)이고 ODbL 라이선스다. 이 스크립트와 결과 파일을 저장소에 함께 둔다.

필요한 것: pip install osmium (pyosmium)
"""
import argparse
import gzip
import math
import struct
import sys

MAGIC = b"RQST"
FORMAT_VERSION = 1

# 앱의 StopKind 와 같은 순서·코드 (BundledStops.KIND_CODES)
KINDS = ["PARK", "MONUMENT", "ARTWORK", "LIBRARY", "VIEWPOINT", "MUSEUM", "FOUNTAIN"]
TYPE_NODE, TYPE_WAY, TYPE_RELATION = 0, 1, 2

POINT_RADIUS = 40
AREA_MIN_RADIUS, AREA_MAX_RADIUS = 40, 120
MAX_NAME = 40
EARTH_RADIUS = 6_371_000.0


def kind_of(tags):
    """앱 OverpassParser.kindOf 와 같은 우선순위: 박물관 > 도서관 > 전망대 > 기념물 > 조형물 > 분수 > 공원"""
    tourism = tags.get("tourism", "")
    amenity = tags.get("amenity", "")
    historic = tags.get("historic", "")
    if tourism == "museum":
        return "MUSEUM"
    if amenity == "library":
        return "LIBRARY"
    if tourism == "viewpoint":
        return "VIEWPOINT"
    if historic in ("monument", "memorial"):
        return "MONUMENT"
    if tourism == "artwork":
        return "ARTWORK"
    if amenity == "fountain":
        return "FOUNTAIN"
    if tags.get("leisure", "") == "park":
        return "PARK"
    return None


def wanted_node(tags):
    """예전 쿼리의 node 문장들"""
    return (
        tags.get("tourism") in ("artwork", "viewpoint", "museum")
        or tags.get("historic") in ("monument", "memorial")
        or tags.get("amenity") in ("library", "fountain")
        or (tags.get("leisure") == "park" and "name" in tags)
    )


def wanted_area(tags, from_way):
    """예전 쿼리의 way·relation 문장들"""
    if tags.get("leisure") == "park" and "name" in tags:
        return True
    if tags.get("tourism") == "museum":
        return True
    if from_way:
        return (
            tags.get("amenity") == "library"
            or tags.get("tourism") == "viewpoint"
            or tags.get("historic") == "monument"
        )
    return False


def name_of(tags):
    for key in ("name:ko", "name"):
        v = (tags.get(key) or "").strip()
        if v:
            return v[:MAX_NAME]
    return ""


def accessible(tags):
    return tags.get("access") not in ("private", "no")


def distance(lat1, lon1, lat2, lon2):
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp, dl = p2 - p1, math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * EARTH_RADIUS * math.asin(math.sqrt(a))


def area_radius(min_lat, min_lon, max_lat, max_lon):
    lat = (min_lat + max_lat) / 2
    lon = (min_lon + max_lon) / 2
    width = distance(lat, min_lon, lat, max_lon)
    height = distance(min_lat, lon, max_lat, lon)
    return int(round(min(max(min(width, height) / 2, AREA_MIN_RADIUS), AREA_MAX_RADIUS)))


def e6(v):
    return int(round(v * 1_000_000))


def collect(path):
    import osmium

    stops = []

    class Handler(osmium.SimpleHandler):
        def node(self, n):
            tags = {t.k: t.v for t in n.tags}
            if not tags or not wanted_node(tags) or not accessible(tags):
                return
            kind = kind_of(tags)
            if kind is None or not n.location.valid():
                return
            lat, lon = n.location.lat, n.location.lon
            stops.append((TYPE_NODE, n.id, kind, lat, lon, POINT_RADIUS, None, name_of(tags)))

        def area(self, a):
            tags = {t.k: t.v for t in a.tags}
            from_way = a.from_way()
            if not tags or not wanted_area(tags, from_way) or not accessible(tags):
                return
            kind = kind_of(tags)
            if kind is None:
                return
            lats, lons = [], []
            try:
                for ring in a.outer_rings():
                    for nr in ring:
                        if nr.location.valid():
                            lats.append(nr.location.lat)
                            lons.append(nr.location.lon)
            except Exception:  # 깨진 외곽선
                return
            if not lats:
                return
            box = (min(lats), min(lons), max(lats), max(lons))
            lat = (box[0] + box[2]) / 2
            lon = (box[1] + box[3]) / 2
            t = TYPE_WAY if from_way else TYPE_RELATION
            stops.append((t, a.orig_id(), kind, lat, lon, area_radius(*box), box, name_of(tags)))

    Handler().apply_file(path, locations=True, idx="flex_mem")

    coverage = None
    try:
        box = osmium.io.Reader(path, osmium.osm.osm_entity_bits.NOTHING).header().box()
        if box.valid():
            coverage = (box.bottom_left.lat, box.bottom_left.lon, box.top_right.lat, box.top_right.lon)
    except Exception:
        coverage = None
    return stops, coverage


def dedupe(stops):
    """같은 요소가 두 번(닫힌 길이 면으로도) 나오면 하나만"""
    seen = set()
    out = []
    for s in stops:
        key = (s[0], s[1])
        if key in seen:
            continue
        seen.add(key)
        out.append(s)
    return out


def write(stops, coverage, date, out_path):
    stops = sorted(dedupe(stops), key=lambda s: (s[3], s[4], s[0], s[1]))
    if coverage is None:
        lats = [s[3] for s in stops] or [0.0]
        lons = [s[4] for s in stops] or [0.0]
        coverage = (min(lats), min(lons), max(lats), max(lons))
    buf = bytearray()
    buf += MAGIC
    buf += struct.pack(">B", FORMAT_VERSION)
    d = date.encode("utf-8")
    buf += struct.pack(">H", len(d)) + d
    buf += struct.pack(">iiii", *(e6(v) for v in coverage))
    buf += struct.pack(">i", len(stops))
    for t, osm_id, kind, lat, lon, radius, box, name in stops:
        buf += struct.pack(">BqBiiB", t, osm_id, KINDS.index(kind), e6(lat), e6(lon), min(max(radius, 1), 255))
        if t != TYPE_NODE:
            buf += struct.pack(">iiii", *(e6(v) for v in box))
        n = name.encode("utf-8")
        buf += struct.pack(">H", len(n)) + n
    with gzip.GzipFile(out_path, "wb", mtime=0) as f:  # mtime=0: 같은 입력이면 같은 파일
        f.write(bytes(buf))
    return stops, coverage


def main(argv):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("input", help=".osm.pbf 또는 .osm 파일")
    ap.add_argument("output", help="결과 파일 (예: app/src/main/assets/stops_kr.bin)")
    ap.add_argument("--date", default="", help="데이터 기준일 (앱 안내에 표시)")
    args = ap.parse_args(argv)
    stops, coverage = collect(args.input)
    stops, coverage = write(stops, coverage, args.date, args.output)
    counts = {k: 0 for k in KINDS}
    for s in stops:
        counts[s[2]] += 1
    named = sum(1 for s in stops if s[7])
    print(f"거점 {len(stops)}곳 (이름 있음 {named}) · 범위 {coverage} · 기준일 {args.date or '-'}")
    for k in KINDS:
        print(f"  {k}: {counts[k]}")


if __name__ == "__main__":
    main(sys.argv[1:])
