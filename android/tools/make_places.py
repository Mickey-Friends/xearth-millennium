#!/usr/bin/env python3
"""Rebuild places.tsv, the offline gazetteer behind "add a place".

Data from GeoNames (https://www.geonames.org/), CC BY 4.0. Download
cities15000.zip, admin1CodesASCII.txt and countryInfo.txt from
https://download.geonames.org/export/dump/ into one directory, then:

    python3 make_places.py DIRECTORY ../app/src/main/assets/places.tsv

Columns: name, ASCII name, region, region code, country, latitude, longitude.
Largest places come first, so search results need no further ranking.
"""
import sys
import zipfile
from pathlib import Path

source, output = Path(sys.argv[1]), Path(sys.argv[2])


def rows(name):
    with open(source / name, encoding="utf-8") as lines:
        return [line.rstrip("\n").split("\t") for line in lines if not line.startswith("#")]


regions = {row[0]: row[1] for row in rows("admin1CodesASCII.txt")}
countries = {row[0]: row[4] for row in rows("countryInfo.txt")}
with zipfile.ZipFile(source / "cities15000.zip") as archive:
    text = archive.read("cities15000.txt").decode("utf-8")
cities = [line.split("\t") for line in text.split("\n") if line]
cities.sort(key=lambda c: (-int(c[14]), c[2], c[0]))

with open(output, "w", encoding="utf-8", newline="\n") as out:
    for c in cities:
        name, ascii_name, code, admin = c[1], c[2], c[8], c[10]
        # Only letter codes mean anything to a person typing "Portland, OR".
        short = admin if admin.isalpha() else ""
        out.write("\t".join([name, ascii_name, regions.get(code + "." + admin, ""), short,
                             countries.get(code, code),
                             "%.4f" % float(c[4]), "%.4f" % float(c[5])]) + "\n")
print(len(cities), "places")
