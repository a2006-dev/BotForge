bf_call() {
  if [ -z "$BF_BRIDGE_DIR" ]; then
    echo '{"ok":false,"error":"BF_BRIDGE_DIR 未注入"}' >&2
    return 1
  fi
  _action="$1"
  _args="$2"
  if [ -z "$_args" ]; then
    _args='{}'
  fi
  _n="$$$(date +%s)$RANDOM"
  _n=$(printf '%s' "$_n" | tr -cd '0-9')
  if [ -z "$_n" ]; then
    _n=1
  fi
  _req="$BF_BRIDGE_DIR/req.$_n.json"
  _res="$BF_BRIDGE_DIR/res.$_n.json"
  printf '{"action":"%s","args":%s}' "$_action" "$_args" > "$_req"
  _i=0
  while [ "$_i" -lt 600 ]; do
    if [ -f "$_res" ]; then
      cat "$_res"
      rm -f "$_res" "$_req"
      return 0
    fi
    sleep 0.05 2>/dev/null || sleep 1
    _i=$((_i + 1))
  done
  rm -f "$_req"
  echo '{"ok":false,"error":"桥接调用超时"}' >&2
  return 1
}
