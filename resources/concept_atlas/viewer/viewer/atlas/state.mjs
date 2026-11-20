import * as squint_core from '../squint-core.js';
import * as tree from './tree.mjs';
import * as atlas_DOT_tree from './tree.mjs';
var details = ["gist", "summary", "full"];
var state = squint_core.atom(({"atlas": null, "focus": null, "format": null, "detail": "full", "trail": [], "overview": false, "sent": ({}), "finished": false}));
var storage_prefix = `${"concept-atlas:"}${location.pathname??''}${":"}`;
var own_key_QMARK_ = function (k) {
if (squint_core.string_QMARK_(k)) {
return k.startsWith(storage_prefix)} else {
return false};

};
var stored = function (k, default$) {
try{
const v_1 = localStorage.getItem(`${storage_prefix??''}${k??''}`);
if ((v_1 == null)) {
return default$} else {
return JSON.parse(v_1)};
}
catch(__2){
return default$;
}
;

};
var store_BANG_ = function (k, v) {
try{
return localStorage.setItem(`${storage_prefix??''}${k??''}`, JSON.stringify(v));
}
catch(__1){
return null;
}
;

};
var seen_base = function (atlas) {
const base_1 = stored("seen-base", null);
if ((base_1 == null)) {
store_BANG_("seen-base", squint_core.get(atlas, "version"));
return squint_core.get(atlas, "version");
} else {
return base_1};

};
var unseen_QMARK_ = function (atlas, id) {
const changed_1 = (() => {
const or_2_3 = squint_core.get(tree.node(atlas, id), "changed");
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
return 0};

})();
return (changed_1 > Math.max((() => {
const or_4_5 = squint_core.get(stored("seen", ({})), id);
if (squint_core.truth_(or_4_5)) {
return or_4_5} else {
return 0};

})(), seen_base(atlas)));

};
var unseen_below_QMARK_ = function (atlas, id) {
const or_1_2 = unseen_QMARK_(atlas, id);
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return squint_core.boolean$(squint_core.some((function (_PERCENT_1) {
return unseen_below_QMARK_(atlas, _PERCENT_1);

}), tree.children(atlas, id)))};

};
var mark_seen_BANG_ = function (atlas, id) {
return store_BANG_("seen", squint_core.assoc(stored("seen", ({})), id, (() => {
const or_1_2 = squint_core.get(tree.node(atlas, id), "changed");
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return 0};

})()));

};
var read_hash = function () {
const q_1 = (new URLSearchParams(location.hash.slice(1)));
return ({"node": q_1.get("node"), "format": q_1.get("format"), "detail": q_1.get("detail")});

};
var write_hash_BANG_ = function () {
const map___1_3 = squint_core.deref(state);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const focus_5 = squint_core.get(map___1_4, "focus");
const format_6 = squint_core.get(map___1_4, "format");
const detail_7 = squint_core.get(map___1_4, "detail");
const q_8 = (new URLSearchParams());
if (squint_core.truth_(focus_5)) {
q_8.set("node", focus_5)};
if (squint_core.truth_(format_6)) {
q_8.set("format", format_6)};
q_8.set("detail", detail_7);
return history.replaceState(null, "", `${"#"}${q_8.toString()??''}`);

};

export { write_hash_BANG_, store_BANG_, mark_seen_BANG_, unseen_below_QMARK_, state, stored, details, read_hash, own_key_QMARK_, unseen_QMARK_ }
