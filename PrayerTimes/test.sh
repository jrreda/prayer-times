#!/bin/zsh
# Checks the calculated times against published Cairo timetables.
set -e
cd "${0:A:h}"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
swiftc -O -o "$tmp/check" Tests/main.swift Shared/PrayerCalculator.swift Shared/Cities.swift Shared/Settings.swift
"$tmp/check" Tests/cairo-published.csv
