# settle.sh: sourced by ../demo. Waits until a service that was just started is the version it should be, and starts it
# again if it isn't. How long to wait, and how many times to try, is in the service's template in the catalogue
# (pkg:template/container-service): the inventory works out where the service stands, and what its template asks for.

# Seconds between two questions, and how many times running the inventory may say nothing before we stop asking it.
SETTLE_EVERY="${SETTLE_EVERY:-1}"
SETTLE_SILENCES="${SETTLE_SILENCES:-10}"

# Where version $2 at $1 stands, as the inventory sees it now: JSON, or nothing if the inventory can't say.
standing() {
  curl -fsS --max-time 5 "$APP_URL/inventory" 2>/dev/null \
    | jq -c --arg where "$1" --arg version "$2" \
      '[.standings // [] | .[] | select(.where == $where and .version == $version)][0] // empty' 2>/dev/null || true
}

# Waits for service $1. Before the app is up there is no inventory to ask, so ./demo's own limit applies
# (wait_for_answer); so it does if the inventory stops answering.
settle() {
  local svc="$1" version where now state silences=0 warned=false
  if ! app_running; then wait_for_answer "$svc"; return; fi
  version="$(deployed_version "$svc")"
  where="$(service_url "$svc")"
  while true; do
    now="$(standing "$where" "$version")"
    state="$(jq -r '.state' <<< "${now:-null}" 2>/dev/null || true)"
    case "$state" in
      CONFIRMED)
        silences=0
        [[ "$(jq -r .answers <<< "$now")" == true ]] && return ;;
      FAILED)
        silences=0
        if jq -e '.actions | index("try-again")' <<< "$now" >/dev/null; then
          echo "$svc: $(jq -r .why <<< "$now"). Starting it again, as its template allows."
          if ! tell_inventory starting "$svc" "$version"; then
            # It can't count this try, and would ask for another for ever.
            start_again "$svc"
            wait_for_answer "$svc"
            return
          fi
          start_again "$svc"
          warned=false
        else
          die "$svc: $(jq -r .why <<< "$now"). Its template allows no more tries, so this is for you to look at: ./demo logs $svc. Nothing has changed for callers."
        fi ;;
      EXPECTED|LOST)
        silences=0
        if [[ "$warned" == false ]] && jq -e '.actions | length > 0' <<< "$now" >/dev/null; then
          echo "$svc hasn't answered as itself yet. Still waiting, for as long as its template allows."
          warned=true
        fi ;;
      *)
        silences=$((silences + 1))
        if [[ "$silences" -ge "$SETTLE_SILENCES" ]]; then
          echo "The inventory can't say how $svc is doing, so waiting without it." >&2
          wait_for_answer "$svc"
          return
        fi ;;
    esac
    sleep "$SETTLE_EVERY"
  done
}
