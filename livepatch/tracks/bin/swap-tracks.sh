#!/system/bin/sh
# LivePatch exec tool for Swap Steering Wheel Track Buttons:
#   swap-tracks.sh <in> <out>
# Writes <in> to <out> with "key 34 CHANNEL_UP" and "key 35 CHANNEL_DOWN" swapped, keeping every
# other byte, as Tilepad 1's PatchManager does. Both lines must be there once each, unswapped.
# Exit 0 when <out> is written, 10 when <in> is already swapped (LivePatch passes it through), and
# 1 otherwise, with the reason as the last line. mksh with toolbox only: no sed, awk or printf.
in=$1 out=$2
[ -r "$in" ] || { echo "swap-tracks: can't read $in"; exit 1; }
rm -f "$out"
up=0 down=0 swapped=0
# A line's words, or nothing when it isn't a key 34/35 line of the right shape.
key_line() {
    case $1 in key[\ \	]*) ;; *) return 1;; esac
    set -f; set -- $1; set +f
    [ "$1" = key ] || return 1
    case $2 in 34|35) ;; *) return 1;; esac
    case $3 in CHANNEL_UP|CHANNEL_DOWN) ;; *) return 1;; esac
    [ $# -eq 3 ] || case $4 in \#*) ;; *) return 1;; esac
    print -r -- "$2 $3"
}
swap() { # $1 line, $2 from, $3 to: the first $2 after the key number becomes $3
    pre=${1%%$2*}; post=${1#*$2}
    print -r -- "$pre$3$post"
}
while :; do
    if IFS= read -r line; then end=nl
    elif [ -n "$line" ]; then end=none
    else break
    fi
    k=$(key_line "$line")
    case $k in
        "34 CHANNEL_UP") up=$((up + 1)); line=$(swap "$line" CHANNEL_UP CHANNEL_DOWN) ;;
        "35 CHANNEL_DOWN") down=$((down + 1)); line=$(swap "$line" CHANNEL_DOWN CHANNEL_UP) ;;
        "34 CHANNEL_DOWN"|"35 CHANNEL_UP") swapped=$((swapped + 1)) ;;
    esac
    if [ $end = nl ]; then print -r -- "$line"; else print -nr -- "$line"; fi
    [ $end = none ] && break
done < "$in" > "$out.tmp" || { rm -f "$out.tmp"; echo "swap-tracks: can't write $out"; exit 1; }
if [ $up = 0 ] && [ $down = 0 ] && [ $swapped = 2 ]; then
    rm -f "$out.tmp"; echo "swap-tracks: $in already has the track buttons swapped"; exit 10
fi
if [ $up != 1 ] || [ $down != 1 ] || [ $swapped != 0 ]; then
    rm -f "$out.tmp"; echo "swap-tracks: $in doesn't have the two track keys once each (34 CHANNEL_UP: $up, 35 CHANNEL_DOWN: $down)"; exit 1
fi
mv "$out.tmp" "$out" || { rm -f "$out.tmp"; echo "swap-tracks: can't write $out"; exit 1; }
