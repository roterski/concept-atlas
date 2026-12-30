import * as squint_core from '../squint-core.js';
import * as frames from './frames.mjs';
import * as atlas_DOT_frames from './frames.mjs';
import * as requests from './requests.mjs';
import * as atlas_DOT_requests from './requests.mjs';
import * as st from './state.mjs';
import * as atlas_DOT_state from './state.mjs';
import { state } from './state.mjs';
import * as tree from './tree.mjs';
import * as atlas_DOT_tree from './tree.mjs';
import * as view from './view.mjs';
import * as atlas_DOT_view from './view.mjs';
var poll_ms = 1000;
var render_BANG_ = function () {
return view.render_BANG_(actions);

};
var focus_BANG_ = function (id, jump_QMARK_) {
const map___1_3 = squint_core.deref(state);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const atlas_5 = squint_core.get(map___1_4, "atlas");
const focus_6 = squint_core.get(map___1_4, "focus");
if (squint_core.truth_(((squint_core.truth_(id)) ? ((() => {
const and_7_8 = tree.node(atlas_5, id);
if (squint_core.truth_(and_7_8)) {
return !squint_core._EQ_(id, focus_6)} else {
return and_7_8};

})()) : (id)))) {
if (squint_core.truth_(focus_6)) {
const temp__23314__auto___9 = tree.parent_id(focus_6);
if (squint_core.truth_(temp__23314__auto___9)) {
const p_10 = temp__23314__auto___9;
st.store_BANG_("last-child", squint_core.assoc(st.stored("last-child", ({})), p_10, focus_6))};
if (squint_core.truth_(jump_QMARK_)) {
squint_core.swap_BANG_(state, squint_core.update, "trail", (function (_PERCENT_1) {
return _PERCENT_1.concat([focus_6]);

}))}};
squint_core.swap_BANG_(state, squint_core.assoc, "focus", id);
st.mark_seen_BANG_(atlas_5, id);
st.write_hash_BANG_();
render_BANG_();
return window.scrollTo(0, 0);
};

};
var up_BANG_ = function () {
return focus_BANG_(tree.parent_id(squint_core.get(squint_core.deref(state), "focus")), false);

};
var down_BANG_ = function () {
const map___1_3 = squint_core.deref(state);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const atlas_5 = squint_core.get(map___1_4, "atlas");
const focus_6 = squint_core.get(map___1_4, "focus");
const kids_7 = tree.children(atlas_5, focus_6);
const last_visited_8 = squint_core.get(st.stored("last-child", ({})), focus_6);
return focus_BANG_(((squint_core.truth_(squint_core.some((function (_PERCENT_1) {
return squint_core._EQ_(last_visited_8, _PERCENT_1);

}), kids_7))) ? (last_visited_8) : (squint_core.first(kids_7))), false);

};
var sideways_BANG_ = function (step) {
return focus_BANG_(tree.sibling(squint_core.get(squint_core.deref(state), "atlas"), squint_core.get(squint_core.deref(state), "focus"), step), false);

};
var read_on_BANG_ = function (step) {
const order_1 = tree.reading_order(squint_core.get(squint_core.deref(state), "atlas"));
return focus_BANG_(squint_core.get(order_1, (order_1.indexOf(squint_core.get(squint_core.deref(state), "focus")) + step)), false);

};
var back_BANG_ = function () {
const trail_1 = squint_core.get(squint_core.deref(state), "trail");
if (squint_core.truth_(squint_core.seq(trail_1))) {
squint_core.swap_BANG_(state, squint_core.assoc, "trail", trail_1.slice(0, -1));
return focus_BANG_(squint_core.last(trail_1), false);
};

};
var set_format_BANG_ = function (kind) {
squint_core.swap_BANG_(state, squint_core.assoc, "format", kind);
st.write_hash_BANG_();
return render_BANG_();

};
var set_detail_BANG_ = function (detail) {
squint_core.swap_BANG_(state, squint_core.assoc, "detail", detail);
st.write_hash_BANG_();
return render_BANG_();

};
var step_detail_BANG_ = function (step) {
const i_1 = (st.details.indexOf(squint_core.get(squint_core.deref(state), "detail")) + step);
const temp__23314__auto___2 = squint_core.get(st.details, i_1);
if (squint_core.truth_(temp__23314__auto___2)) {
const d_3 = temp__23314__auto___2;
return set_detail_BANG_(d_3);
};

};
var focused_node = function () {
return tree.node(squint_core.get(squint_core.deref(state), "atlas"), squint_core.get(squint_core.deref(state), "focus"));

};
var pick_kind_BANG_ = function (kind) {
if (squint_core.truth_(kind)) {
if (squint_core.truth_(squint_core.some((function (_PERCENT_1) {
return squint_core._EQ_(kind, _PERCENT_1);

}), view.ready_kinds(focused_node())))) {
return set_format_BANG_(kind)} else {
if (squint_core.truth_(requests.awaiting_QMARK_(squint_core.get(squint_core.deref(state), "atlas"), "rerepresent", squint_core.get(squint_core.deref(state), "focus"), kind))) {
return null} else {
if ("else") {
requests.send_now_BANG_(({"type": "rerepresent", "node": squint_core.get(squint_core.deref(state), "focus"), "kind": kind}));
return render_BANG_();
} else {
return null}}};
};

};
var cycle_format_BANG_ = function () {
const ready_1 = view.ready_kinds(focused_node());
const i_2 = ready_1.indexOf(view.shown_kind(focused_node()));
if (squint_core.truth_(squint_core.seq(ready_1))) {
return set_format_BANG_(squint_core.get(ready_1, squint_core.mod((i_2 + 1), squint_core.count(ready_1))));
};

};
var rerepresent_wait_ms = 300;
var compose_BANG_ = function () {
const box_1 = document.getElementById("atlas-compose-text");
const kind_2 = document.getElementById("atlas-compose-type").value;
const text_3 = box_1.value.trim();
const node_4 = squint_core.get(squint_core.deref(state), "focus");
const shown_5 = view.shown_kind(focused_node());
const left_out_QMARK__6 = squint_core.get(squint_core.deref(state), "without-settings");
const settings_7 = ((squint_core.truth_(left_out_QMARK__6)) ? (null) : (frames.shown_settings()));
const settled_8 = (function (limit_ms) {
if (squint_core.truth_(left_out_QMARK__6)) {
return Promise.resolve(null)} else {
return frames.settled_settings(limit_ms)};

});
const clear_box_BANG__9 = (function () {
if (squint_core._EQ_(text_3, box_1.value.trim())) {
box_1.value = "";
return st.store_BANG_("composer", "");
};

});
if (squint_core.truth_((() => {
const and_10_11 = squint_core.seq(text_3);
if (squint_core.truth_(and_10_11)) {
return squint_core.not(squint_core.get(squint_core.deref(state), "rerepresent-waiting"))} else {
return and_10_11};

})())) {
const G__13_12 = kind_2;
switch (G__13_12) {case "comment":
requests.save_comment_BANG_(node_4, text_3);
clear_box_BANG__9();

break;
case "rerepresent":
squint_core.swap_BANG_(state, squint_core.assoc, "rerepresent-waiting", true);
settled_8(rerepresent_wait_ms).then((function (latest) {
squint_core.swap_BANG_(state, squint_core.assoc, "rerepresent-waiting", false);
requests.send_now_BANG_(requests.with_settings(({"type": "rerepresent", "node": node_4, "kind": shown_5, "text": text_3}), latest));
clear_box_BANG__9();
return render_BANG_();

}));

break;
default:
const id_14 = requests.add_draft_BANG_(requests.with_settings(({"type": kind_2, "node": node_4, "text": text_3}), settings_7));
clear_box_BANG__9();
settled_8(null).then((function (latest) {
if (!squint_core._EQ_(latest, settings_7)) {
requests.set_draft_settings_BANG_(id_14, latest);
return render_BANG_();
};

}))};
squint_core.swap_BANG_(state, squint_core.assoc, "without-settings", false);
return render_BANG_();
};

};
var actions = ({"request-kind!": pick_kind_BANG_, "open-interactive!": (function (id) {
squint_core.swap_BANG_(state, squint_core.assoc, "format", "interactive", "detail", "full");
focus_BANG_(id, true);
st.write_hash_BANG_();
return render_BANG_();

}), "set-format!": set_format_BANG_, "compose!": compose_BANG_, "go!": (function (id, kind) {
if (squint_core.truth_(kind)) {
squint_core.swap_BANG_(state, squint_core.assoc, "format", kind)};
focus_BANG_(id, true);
if (squint_core.truth_(kind)) {
st.write_hash_BANG_();
return render_BANG_();
};

}), "expand!": (function () {
const map___1_3 = squint_core.deref(state);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const atlas_5 = squint_core.get(map___1_4, "atlas");
const focus_6 = squint_core.get(map___1_4, "focus");
if (squint_core.truth_(requests.awaiting_QMARK_(atlas_5, "expand", focus_6, null))) {
} else {
requests.send_now_BANG_(({"type": "expand", "node": focus_6}))};
return render_BANG_();

}), "go-link!": (function (id) {
return focus_BANG_(id, true);

}), "composer-typed!": (function (text) {
return st.store_BANG_("composer", text);

}), "remove-draft!": (function (id) {
requests.remove_draft_BANG_(id);
return render_BANG_();

}), "set-detail!": set_detail_BANG_, "send-round!": (function () {
requests.send_round_BANG_();
return render_BANG_();

}), "finish!": (function () {
requests.finish_BANG_();
return render_BANG_();

}), "toggle-overview!": (function () {
squint_core.swap_BANG_(state, squint_core.update, "overview", squint_core.not);
return render_BANG_();

}), "toggle-settings!": (function () {
squint_core.swap_BANG_(state, squint_core.update, "without-settings", squint_core.not);
return view.draw_settings_BANG_(actions);

})});
var typing_QMARK_ = function (e) {
const t_1 = e.target;
if (squint_core.contains_QMARK_((new Set (["INPUT", "TEXTAREA", "SELECT"])), t_1.tagName)) {
return true} else {
return t_1.isContentEditable};

};
var on_key = function (e) {
if (squint_core.truth_((() => {
const or_1_2 = typing_QMARK_(e);
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
const or_3_4 = e.metaKey;
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
const or_5_6 = e.ctrlKey;
if (squint_core.truth_(or_5_6)) {
return or_5_6} else {
const or_7_8 = e.altKey;
if (squint_core.truth_(or_7_8)) {
return or_7_8} else {
return (squint_core.get(squint_core.deref(state), "focus") == null)};
};
};
};

})())) {
return null} else {
const k_9 = e.key;
const move_10 = (() => {
const G__14_11 = k_9;
switch (G__14_11) {case "ArrowUp":
return up_BANG_;

break;
case "k":
return up_BANG_;

break;
case "ArrowDown":
return down_BANG_;

break;
case "j":
return down_BANG_;

break;
case "ArrowLeft":
return function () {
return sideways_BANG_(-1);

};

break;
case "h":
return function () {
return sideways_BANG_(-1);

};

break;
case "ArrowRight":
return function () {
return sideways_BANG_(1);

};

break;
case "l":
return function () {
return sideways_BANG_(1);

};

break;
case "n":
return function () {
return read_on_BANG_(1);

};

break;
case "p":
return function () {
return read_on_BANG_(-1);

};

break;
case "+":
return function () {
return step_detail_BANG_(1);

};

break;
case "=":
return function () {
return step_detail_BANG_(1);

};

break;
case "-":
return function () {
return step_detail_BANG_(-1);

};

break;
case "f":
return cycle_format_BANG_;

break;
case "o":
return squint_core.get(actions, "toggle-overview!");

break;
case "Backspace":
return back_BANG_;

break;
case "Escape":
return function () {
if (squint_core.truth_(squint_core.get(squint_core.deref(state), "overview"))) {
return squint_core.get(actions, "toggle-overview!")();
};

};

break;
default:
if (squint_core.truth_(squint_core.re_matches(/[1-8]/, k_9))) {
return function () {
return set_format_BANG_(squint_core.get(view.kinds, (squint_core.parse_long(k_9) - 1)));

};
}};

})();
if (squint_core.truth_(move_10)) {
e.preventDefault();
return move_10();
};
};

};
var adopt_BANG_ = function (atlas) {
const map___1_3 = squint_core.deref(state);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const focus_5 = squint_core.get(map___1_4, "focus");
const wanted_6 = ((squint_core.truth_(focus_5)) ? (focus_5) : (squint_core.get(st.read_hash(), "node")));
const keep_7 = ((squint_core.truth_(((squint_core.truth_(wanted_6)) ? (tree.node(atlas, wanted_6)) : (wanted_6)))) ? (wanted_6) : (squint_core.get(atlas, "root")));
squint_core.swap_BANG_(state, squint_core.assoc, "atlas", atlas, "focus", keep_7);
if (squint_core.truth_(((squint_core.truth_(keep_7)) ? (!squint_core._EQ_(keep_7, focus_5)) : (keep_7)))) {
st.mark_seen_BANG_(atlas, keep_7);
st.write_hash_BANG_()};
return render_BANG_();

};
var newer_QMARK_ = function (p__15) {
const map___1_3 = p__15;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const version_5 = squint_core.get(map___1_4, "version");
const shown_6 = squint_core.get(squint_core.deref(state), "atlas");
if ((shown_6 == null)) {
return true} else {
return (version_5 > squint_core.get(shown_6, "version"))};

};
var fetched = async function (file) {
const r_1 = (await fetch(file, ({"cache": "no-store"})));
if (squint_core.truth_(r_1.ok)) {
return (await r_1.json());
};

};
var poll_BANG_ = async function () {
try{
const latest_1 = ((squint_core.truth_(squint_core.get(squint_core.deref(state), "atlas"))) ? ((await fetched("version.json"))) : (null));
if (squint_core.truth_((((latest_1 == null)) || (newer_QMARK_(latest_1))))) {
const atlas_2 = (await fetched("map.json"));
if (squint_core.truth_(((squint_core.truth_(atlas_2)) ? (newer_QMARK_(atlas_2)) : (atlas_2)))) {
return adopt_BANG_(atlas_2);
};
};
}
catch(__3){
return null;
}
;

};
var restore_view_BANG_ = function () {
const map___1_3 = st.read_hash();
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const format_5 = squint_core.get(map___1_4, "format");
const detail_6 = squint_core.get(map___1_4, "detail");
if (squint_core.truth_(squint_core.some((function (_PERCENT_1) {
return squint_core._EQ_(format_5, _PERCENT_1);

}), view.kinds))) {
squint_core.swap_BANG_(state, squint_core.assoc, "format", format_5)};
if (squint_core.truth_(squint_core.some((function (_PERCENT_1) {
return squint_core._EQ_(detail_6, _PERCENT_1);

}), st.details))) {
return squint_core.swap_BANG_(state, squint_core.assoc, "detail", detail_6);
};

};
var start_BANG_ = async function () {
view.mount_BANG_(actions);
frames.listen_BANG_((function () {
return view.draw_settings_BANG_(actions);

}));
restore_view_BANG_();
document.addEventListener("keydown", on_key);
window.addEventListener("storage", (function (e) {
if (squint_core.truth_(st.own_key_QMARK_(e.key))) {
return render_BANG_();
};

}));
window.addEventListener("hashchange", (function (_) {
restore_view_BANG_();
const id_1 = squint_core.get(st.read_hash(), "node");
if (squint_core.truth_(((squint_core.truth_(id_1)) ? (!squint_core._EQ_(id_1, squint_core.get(squint_core.deref(state), "focus"))) : (id_1)))) {
return focus_BANG_(id_1, true)} else {
return render_BANG_()};

}));
(await requests.load_sent_BANG_());
(await poll_BANG_());
return setInterval(poll_BANG_, poll_ms);

};
start_BANG_();

export { poll_ms, rerepresent_wait_ms, actions, poll_BANG_, start_BANG_ }
