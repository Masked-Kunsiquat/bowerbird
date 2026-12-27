#!/usr/bin/env bash
# Runs one round of invented examples against Nano on a phone and brings the raw answers back.
#   bash tools/nano/run_round.sh <adb serial> lattice|hangr <set folder> [round, default questions]
# The set folder holds <round>.json; the answers go to its results/<date>-<round>.jsonl (-2, -3 for more that day).
# It touches only the debug app: it copies the round in, opens the lab, waits, and copies the answers out.
set -euo pipefail
export MSYS_NO_PATHCONV=1
serial=$1 app=$2 set=${3%/} round=${4:-questions}
case $app in
  lattice) id=com.lattice.debug activity=com.lattice.debug.LatticeNanoLabActivity ;;
  hangr) id=com.closet.debug activity=com.closet.debug.HangrNanoLabActivity ;;
  *) echo "the app is lattice or hangr"; exit 2 ;;
esac
[[ $round =~ ^[A-Za-z0-9_-]{1,40}$ ]] || { echo "bad round name"; exit 2; }
test -f "$set/$round.json" || { echo "no $set/$round.json"; exit 2; }
on_phone() { adb -s "$serial" "$@"; }
on_phone shell pm path "$id" >/dev/null || { echo "$id is not installed"; exit 1; }
# As the app itself, in its private folder (only a debug app allows that).
as_app() { on_phone "$1" "run-as $id sh -c '$2'"; }
dir=files/nano-lab
name="$set/results/$(date +%Y-%m-%d)-$round" out=$name.jsonl n=1
while [[ -e $out ]]; do out=$name-$((++n)).jsonl; done
mkdir -p "$set/results"
as_app shell "mkdir -p $dir && rm -f $dir/$round.results.jsonl"
as_app exec-in "cat > $dir/$round.json" <"$set/$round.json"
on_phone shell am start -S -n "$id/$activity" --es round "$round" >/dev/null
before='' quiet=0 i=0
# One request can wait about a minute for a busy Nano on top of its own time, and a model may have to
# download first: give up only after 10 minutes without a new line.
while ((quiet < 120)); do
  i=$((i + 1))
  sleep 5
  if ((i == 6)) && ! as_app shell "test -f $dir/$round.results.jsonl"; then
    echo "the lab wrote nothing in 30 seconds: its screen says why"
    exit 1
  fi
  last=$(as_app exec-out "tail -n 1 $dir/$round.results.jsonl 2>/dev/null" || true)
  if [[ $last == '{"end":'* ]]; then
    as_app exec-out "cat $dir/$round.results.jsonl" >"$out"
    echo "$last"
    echo "saved $out"
    [[ $last == '{"end":"done"'* ]]
    exit
  fi
  if [[ $last == "$before" ]]; then quiet=$((quiet + 1)); else quiet=0 before=$last; fi
done
as_app exec-out "cat $dir/$round.results.jsonl" >"$out" || true
echo "nothing new for 10 minutes: is the phone unlocked, with the lab on screen? What there was is in $out"
exit 1
