import * as squint_core from '../squint-core.js';
import * as state from './state.mjs';
import * as atlas_DOT_state from './state.mjs';
var new_id = function (prefix) {
return `${prefix??''}-${Date.now().toString(36)??''}-${Math.random().toString(36).slice(2, 8)??''}`;

};
var record_BANG_ = function (id, value) {
window.htmlChannel.record(id, value);
return squint_core.swap_BANG_(state.state, squint_core.assoc_in, ["sent", id], ({"value": value, "at": (new Date()).toISOString()}));

};
var target_BANG_ = function (id) {
return window.htmlChannel.record("deeper", id);

};
var send_now_BANG_ = function (request) {
const id_1 = new_id("req");
record_BANG_(id_1, request);
return target_BANG_(id_1);

};
var drafts = function () {
return state.stored("drafts", []);

};
var add_draft_BANG_ = function (request) {
const id_1 = new_id("req");
state.store_BANG_("drafts", drafts().concat([squint_core.assoc(request, "id", id_1)]));
return id_1;

};
var with_settings = function (request, settings) {
if (squint_core.truth_(settings)) {
return squint_core.assoc(request, "settings", settings)} else {
return squint_core.dissoc(request, "settings")};

};
var set_draft_settings_BANG_ = function (id, settings) {
return state.store_BANG_("drafts", drafts().map((function (_PERCENT_1) {
if (squint_core._EQ_(id, squint_core.get(_PERCENT_1, "id"))) {
return with_settings(_PERCENT_1, settings)} else {
return _PERCENT_1};

})));

};
var remove_draft_BANG_ = function (id) {
return state.store_BANG_("drafts", drafts().filter((function (_PERCENT_1) {
return !squint_core._EQ_(id, squint_core.get(_PERCENT_1, "id"));

})));

};
var send_round_BANG_ = function () {
const queued_1 = drafts();
if (squint_core.truth_(squint_core.seq(queued_1))) {
for (let G__2 of squint_core.iterable(queued_1)) {
const d_3 = G__2;
record_BANG_(squint_core.get(d_3, "id"), squint_core.dissoc(d_3, "id"))
};
const round_4 = new_id("round");
record_BANG_(round_4, ({"type": "round", "requests": squint_core.mapv("id", queued_1)}));
target_BANG_(round_4);
return state.store_BANG_("drafts", []);
};

};
var save_comment_BANG_ = function (node, text) {
return record_BANG_(new_id("note"), ({"type": "comment", "node": node, "text": text}));

};
var finish_BANG_ = function () {
const id_1 = new_id("end");
record_BANG_(id_1, ({"type": "end"}));
target_BANG_(id_1);
return squint_core.swap_BANG_(state.state, squint_core.assoc, "finished", true);

};
var load_sent_BANG_ = async function () {
try{
const r_1 = (await fetch("_decisions?page=atlas", ({"cache": "no-store"})));
if (squint_core.truth_(r_1.ok)) {
const decisions_2 = squint_core.get((await r_1.json()), "decisions");
for (let G__3 of squint_core.iterable(Object.entries(decisions_2))) {
const vec___4_7 = G__3;
const id_8 = squint_core.nth(vec___4_7, 0, null);
const entry_9 = squint_core.nth(vec___4_7, 1, null);
if (((!(squint_core.get(entry_9, "value") == null)) && (!(squint_core.get(squint_core.get(entry_9, "value"), "type") == null)))) {
squint_core.swap_BANG_(state.state, squint_core.assoc_in, ["sent", id_8], ({"value": squint_core.get(entry_9, "value"), "at": squint_core.get(entry_9, "at")}))}
}
return null;
};
}
catch(__10){
return null;
}
;

};
var status = function (atlas, id) {
if (!(squint_core.get(squint_core.get(atlas, "resolved"), id) == null)) {
return "answered"} else {
if (("filling" === squint_core.get(atlas, "status"))) {
return "queued"} else {
if ("else") {
return "sent"} else {
return null}}};

};
var awaiting_QMARK_ = function (atlas, type, node, kind) {
return squint_core.boolean$(squint_core.some((function (p__16) {
const map___1_3 = p__16;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const value_5 = squint_core.get(map___1_4, "value");
const state_6 = squint_core.get(map___1_4, "state");
if (squint_core._EQ_(type, squint_core.get(value_5, "type"))) {
if (squint_core._EQ_(node, squint_core.get(value_5, "node"))) {
if ((((kind == null)) || (squint_core._EQ_(kind, squint_core.get(value_5, "kind"))))) {
return !("answered" === state_6)} else {
return false}} else {
return false}} else {
return false};

}), all(atlas)));

};
var all = function (atlas) {
const sent_1 = squint_core.get(squint_core.deref(state.state), "sent");
const resolved_2 = (() => {
const or_3_4 = squint_core.get(atlas, "resolved");
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
return ({})};

})();
const ids_5 = Array.from((new Set(Object.keys(sent_1).concat(Object.keys(resolved_2)))));
const rows_6 = squint_core.lazy((function* () {
for (let G__7 of squint_core.iterable(ids_5)) {
const id_8 = G__7;
const mine_9 = squint_core.get(sent_1, id_8);
const done_10 = squint_core.get(resolved_2, id_8);
const value_11 = (yield* (function* () {
const or_12_13 = squint_core.get(mine_9, "value");
if (squint_core.truth_(or_12_13)) {
return or_12_13} else {
return squint_core.get(done_10, "request")};

})());
if (squint_core.truth_(((squint_core.truth_(value_11)) ? (!squint_core.contains_QMARK_((new Set (["round", "end"])), squint_core.get(value_11, "type"))) : (value_11)))) {
yield ({"id": id_8, "value": value_11, "at": (yield* (function* () {
const or_14_15 = squint_core.get(mine_9, "at");
if (squint_core.truth_(or_14_15)) {
return or_14_15} else {
return squint_core.get(done_10, "at")};

})()), "state": ((("comment" === squint_core.get(value_11, "type"))) ? ("note") : (status(atlas, id_8))), "by": (yield* (function* () {
const or_16_17 = squint_core.get(done_10, "by");
if (squint_core.truth_(or_16_17)) {
return or_16_17} else {
return []};

})()), "note": squint_core.get(done_10, "note")});}
}
return null;

}));
return squint_core.vec(squint_core.sort_by("at", rows_6)).reverse();

};

export { awaiting_QMARK_, send_now_BANG_, save_comment_BANG_, drafts, remove_draft_BANG_, set_draft_settings_BANG_, load_sent_BANG_, add_draft_BANG_, status, send_round_BANG_, all, finish_BANG_, with_settings }
