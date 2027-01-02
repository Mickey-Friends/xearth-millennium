#!/usr/bin/env python3
"""Rebuild cities.tsv and zips.tsv, the offline lookup behind "add a city".

Data from GeoNames (https://www.geonames.org/), CC BY 4.0. Download into one
directory:

    https://download.geonames.org/export/dump/  cities15000.zip, cities500.zip,
                                                admin1CodesASCII.txt, countryInfo.txt
    https://download.geonames.org/export/zip/US.zip  (save as zipUS.zip)

    python3 make_cities.py DIRECTORY ../app/src/main/assets

cities.tsv: name, ASCII name, region, region code, country, country code,
latitude, longitude, time zone, population. Largest first.
zips.tsv: US ZIP code, place, state, latitude, longitude, time zone. The postal
file carries no zone, so each code takes that of the nearest town in its state.
"""
import math
import sys
import zipfile
from pathlib import Path

source, output = Path(sys.argv[1]), Path(sys.argv[2])


def rows(name):
    with open(source / name, encoding="utf-8") as lines:
        return [line.rstrip("\n").split("\t") for line in lines if not line.startswith("#")]


def zipped(archive, name):
    with zipfile.ZipFile(source / archive) as z:
        return [line.split("\t") for line in z.read(name).decode("utf-8").split("\n") if line]


regions = {row[0]: row[1] for row in rows("admin1CodesASCII.txt")}
countries = {row[0]: row[4] for row in rows("countryInfo.txt")}

cities = zipped("cities15000.zip", "cities15000.txt")
cities.sort(key=lambda c: (-int(c[14]), c[2], c[0]))
with open(output / "cities.tsv", "w", encoding="utf-8", newline="\n") as out:
    for c in cities:
        code, admin = c[8], c[10]
        short = admin if admin.isalpha() else ""
        out.write("\t".join([c[1], c[2], regions.get(code + "." + admin, ""), short,
                             countries.get(code, code), code,
                             "%.4f" % float(c[4]), "%.4f" % float(c[5]), c[17], c[14]]) + "\n")

towns = {}
for c in zipped("cities500.zip", "cities500.txt"):
    if c[8] == "US" and c[17]:
        towns.setdefault(c[10], []).append((float(c[4]), float(c[5]), c[17]))
everywhere = [t for state in towns.values() for t in state]


def zone(state, lat, lon):
    k = math.cos(math.radians(lat))
    return min(towns.get(state) or everywhere,
               key=lambda t: (t[0] - lat) ** 2 + ((t[1] - lon) * k) ** 2)[2]


codes = {}
for f in zipped("zipUS.zip", "US.txt"):
    code, place, state, lat, lon = f[1], f[2], f[4], f[9], f[10]
    # Military mail codes have no place on a map.
    if len(code) == 5 and code.isdigit() and lat and state and state not in ("AA", "AE", "AP"):
        codes[code] = (place, state, float(lat), float(lon))
with open(output / "zips.tsv", "w", encoding="utf-8", newline="\n") as out:
    for code, (place, state, lat, lon) in sorted(codes.items()):
        out.write("\t".join([code, place, state, "%.4f" % lat, "%.4f" % lon,
                             zone(state, lat, lon)]) + "\n")
print(len(cities), "cities,", len(codes), "ZIP codes")
