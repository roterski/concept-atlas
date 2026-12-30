import * as squint_core from '../squint-core.js';
import * as body from './body.mjs';
import * as atlas_DOT_body from './body.mjs';
import * as frames from './frames.mjs';
import * as atlas_DOT_frames from './frames.mjs';
import * as requests from './requests.mjs';
import * as atlas_DOT_requests from './requests.mjs';
import * as st from './state.mjs';
import * as atlas_DOT_state from './state.mjs';
import { state } from './state.mjs';
import * as tree from './tree.mjs';
import * as atlas_DOT_tree from './tree.mjs';
var kinds = ["explanation", "analogy", "diagram", "example", "formal", "contrast", "check", "interactive"];
var request_labels = ({"expand": "Go deeper", "rerepresent": "Explain differently", "question": "Question", "flag": "Flag", "comment": "Note to self"});
var append_BANG_ = function (parent, child) {
if ((child == null)) {
return null} else {
if (((squint_core.string_QMARK_(child)) || (squint_core.number_QMARK_(child)))) {
return parent.append(`${child??''}`)} else {
if (squint_core.truth_((() => {
const c__23641__auto___1 = Node;
const x__23642__auto___2 = child;
const ret__23643__auto___3 = (x__23642__auto___2 instanceof c__23641__auto___1);
return ret__23643__auto___3;

})())) {
return parent.append(child)} else {
if ("else") {
for (let G__4 of squint_core.iterable(child)) {
const c_5 = G__4;
append_BANG_(parent, c_5)
}
return null} else {
return null}}}};

};
var el = /* @__PURE__ */ (() => {
const impl21_1 = (function (tag, attrs, children) {
const parts_2 = tag.split(".");
const e_3 = document.createElement(squint_core.first(parts_2));
if ((squint_core.count(parts_2) > 1)) {
e_3.className = parts_2.slice(1).join(" ")};
for (let G__4 of squint_core.iterable(Object.entries(((squint_core.truth_(attrs)) ? (attrs) : (({})))))) {
const vec___5_8 = G__4;
const k_9 = squint_core.nth(vec___5_8, 0, null);
const v_10 = squint_core.nth(vec___5_8, 1, null);
if ((((v_10 == null)) || (squint_core.false_QMARK_(v_10)))) {
} else {
if (squint_core.truth_((() => {
const and_11_12 = k_9.startsWith("on");
if (squint_core.truth_(and_11_12)) {
return squint_core.fn_QMARK_(v_10)} else {
return and_11_12};

})())) {
e_3.addEventListener(k_9.slice(2), v_10)} else {
if ("else") {
e_3.setAttribute(k_9, ((squint_core.true_QMARK_(v_10)) ? ("") : (v_10)))} else {
}}}
};
append_BANG_(e_3, children);
return e_3;

});
const f17 = (function (arg18, arg19, ...rest20) {
const self__23546__auto___13 = this;
return impl21_1.call(self__23546__auto___13, arg18, arg19, (((rest20.length === 0)) ? (null) : (rest20)));

});
(f17["squint$lang$variadic"] = impl21_1);
return f17;

})();
var region = function (id) {
return document.getElementById(id);

};
var fill_BANG_ = /* @__PURE__ */ (() => {
const impl25_1 = (function (id, children) {
const r_2 = region(id);
r_2.replaceChildren();
return append_BANG_(r_2, children);

});
const f22 = (function (arg23, ...rest24) {
const self__23546__auto___3 = this;
return impl25_1.call(self__23546__auto___3, arg23, (((rest24.length === 0)) ? (null) : (rest24)));

});
(f22["squint$lang$variadic"] = impl25_1);
return f22;

})();
var ready_kinds = function (n) {
return squint_core.filterv((function (_PERCENT_1) {
return ("ready" === squint_core.get(squint_core.get(squint_core.get(n, "representations"), _PERCENT_1), "status"));

}), kinds);

};
var shown_kind = function (n) {
const ready_1 = ready_kinds(n);
const sticky_2 = squint_core.get(squint_core.deref(state), "format");
if (squint_core.truth_(squint_core.some((function (_PERCENT_1) {
return squint_core._EQ_(sticky_2, _PERCENT_1);

}), ready_1))) {
return sticky_2} else {
return squint_core.first(ready_1)};

};
var badge_new = function (atlas, id) {
if (squint_core.truth_(st.unseen_below_QMARK_(atlas, id))) {
return el("span.atlas-new", ({"title": "Changed since you last looked"}), "new");
};

};
var card = function (atlas, id, label, p__26) {
const map___1_3 = p__26;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const go_BANG__5 = squint_core.get(map___1_4, "go!");
const n_6 = tree.node(atlas, id);
return el(`${"button.atlas-card"}${((squint_core.truth_(tree.filled_QMARK_(n_6))) ? ("") : (".atlas-gist-only"))??''}`, ({"type": "button", "onclick": (function () {
return go_BANG__5(id);

}), "data-node": id, "title": ((squint_core.truth_(tree.filled_QMARK_(n_6))) ? (null) : ("Only a gist so far"))}), ((squint_core.truth_(label)) ? (el("span.atlas-card-label", ({}), label)) : (null)), el("strong", ({}), squint_core.get(n_6, "title")), badge_new(atlas, id), el("span.atlas-card-gist", ({}), squint_core.get(n_6, "gist")));

};
var draw_head_BANG_ = function (atlas, p__27) {
const map___1_3 = p__27;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const toggle_overview_BANG__5 = squint_core.get(map___1_4, "toggle-overview!");
const finish_BANG__6 = squint_core.get(map___1_4, "finish!");
const nodes_7 = Object.values(squint_core.get(atlas, "nodes"));
const unfilled_8 = squint_core.count(squint_core.remove(tree.filled_QMARK_, nodes_7));
return fill_BANG_("atlas-head", el("div.atlas-head-text", ({}), el("h1", ({}), (() => {
const or_9_10 = squint_core.not_empty(squint_core.get(atlas, "concept"));
if (squint_core.truth_(or_9_10)) {
return or_9_10} else {
return "Concept atlas"};

})()), el("p.atlas-scope", ({}), ((squint_core.truth_(squint_core.not_empty(squint_core.get(atlas, "audience")))) ? (el("span", ({}), el("b", ({}), "For: "), squint_core.get(atlas, "audience"))) : (null)), ((squint_core.truth_(squint_core.not_empty(squint_core.get(atlas, "goal")))) ? (el("span", ({}), el("b", ({}), "Goal: "), squint_core.get(atlas, "goal"))) : (null))), ((("filling" === squint_core.get(atlas, "status"))) ? (el("p.atlas-filling", ({"role": "status"}), "Still being filled: ", unfilled_8, " of ", squint_core.count(nodes_7), " nodes have only a gist. You can read already; requests wait until it is done.")) : (null))), el("div.atlas-head-actions", ({}), el("button", ({"type": "button", "onclick": toggle_overview_BANG__5, "title": "Whole tree (o)"}), "Overview"), ((squint_core.truth_(squint_core.get(squint_core.deref(state), "finished"))) ? (el("span.atlas-finished", ({}), "Finished. The map stays here and can be reopened.")) : (el("button", ({"type": "button", "onclick": finish_BANG__6, "title": "Tell the agent you are done"}), "Finish")))));

};
var draw_crumbs_BANG_ = function (atlas, focus, p__28) {
const map___1_3 = p__28;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const go_BANG__5 = squint_core.get(map___1_4, "go!");
return fill_BANG_("atlas-crumbs", squint_core.lazy((function* () {
for (let G__6 of squint_core.iterable(tree.path(focus))) {
const id_7 = G__6;
const n_8 = tree.node(atlas, id_7);
yield ((squint_core._EQ_(id_7, focus)) ? (el("span.atlas-crumb-here", ({"aria-current": "location"}), squint_core.get(n_8, "title"))) : (squint_core.vector(el("button.atlas-crumb", ({"type": "button", "onclick": (function () {
return go_BANG__5(id_7);

}), "title": squint_core.get(n_8, "gist")}), squint_core.get(n_8, "title")), el("span.atlas-crumb-sep", ({"aria-hidden": "true"}), "›"))));
}
return null;

})));

};
var draw_things_to_try_BANG_ = function (atlas, focus, p__29) {
const map___1_3 = p__29;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const open_interactive_BANG__5 = squint_core.get(map___1_4, "open-interactive!");
const ids_6 = ((squint_core._EQ_(focus, squint_core.get(atlas, "root"))) ? (squint_core.filterv((function (_PERCENT_1) {
return squint_core.some((function (k) {
return ("interactive" === k);

}), ready_kinds(tree.node(atlas, _PERCENT_1)));

}), tree.reading_order(atlas))) : (null));
return fill_BANG_("atlas-things-to-try", ((squint_core.truth_(squint_core.seq(ids_6))) ? (squint_core.vector(el("h3", ({"id": "atlas-things-to-try-title"}), "Things to try"), el("ul", ({"aria-labelledby": "atlas-things-to-try-title"}), squint_core.lazy((function* () {
for (let G__7 of squint_core.iterable(ids_6)) {
const id_8 = G__7;
const n_9 = tree.node(atlas, id_8);
yield el("li", ({}), el("button", ({"type": "button", "onclick": (function () {
return open_interactive_BANG__5(id_8);

}), "data-node": id_8, "title": squint_core.get(n_9, "gist")}), squint_core.get(n_9, "title")));
}
return null;

}))))) : (null)));

};
var chips = function (atlas, focus, n, p__30) {
const map___1_3 = p__30;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const set_format_BANG__5 = squint_core.get(map___1_4, "set-format!");
const set_detail_BANG__6 = squint_core.get(map___1_4, "set-detail!");
const request_kind_BANG__7 = squint_core.get(map___1_4, "request-kind!");
const ready_8 = ready_kinds(n);
const shown_9 = shown_kind(n);
return squint_core.vector(el("div.atlas-dial", ({"role": "group", "aria-label": "Detail"}), squint_core.lazy((function* () {
for (let G__10 of squint_core.iterable(st.details)) {
const d_11 = G__10;
yield el("button", ({"type": "button", "aria-pressed": `${squint_core._EQ_(d_11, squint_core.get(squint_core.deref(state), "detail"))}`, "onclick": (function () {
return set_detail_BANG__6(d_11);

})}), d_11);
}
return null;

}))), el("div.atlas-kinds", ({"role": "group", "aria-label": "Format"}), squint_core.lazy((function* () {
for (let G__12 of squint_core.iterable(kinds)) {
const k_13 = G__12;
yield ((squint_core.truth_(squint_core.some((function (_PERCENT_1) {
return squint_core._EQ_(k_13, _PERCENT_1);

}), ready_8))) ? (el("button", ({"type": "button", "aria-pressed": `${squint_core._EQ_(k_13, shown_9)}`, "onclick": (function () {
return set_format_BANG__5(k_13);

})}), k_13)) : (((squint_core.truth_(requests.awaiting_QMARK_(atlas, "rerepresent", focus, k_13))) ? (el("button.atlas-requestable", ({"type": "button", "disabled": true, "title": "Requested; not answered yet"}), k_13, " …")) : ((("else") ? (el("button.atlas-requestable", ({"type": "button", "onclick": (function () {
return request_kind_BANG__7(k_13);

}), "title": `${"Not written yet: ask for "}${k_13??''}`}), "+ ", k_13)) : (null))))));
}
return null;

}))));

};
var draw_body_BANG_ = function (focus, n) {
const holder_1 = region("atlas-body");
const answers_2 = region("atlas-answers");
const kind_3 = shown_kind(n);
const detail_4 = squint_core.get(squint_core.deref(state), "detail");
const key_5 = [focus, kind_3, squint_core.get(squint_core.deref(state), "format"), detail_4, (() => {
const or_6_7 = squint_core.get(n, "changed");
if (squint_core.truth_(or_6_7)) {
return or_6_7} else {
return 0};

})()].join("|");
if (!squint_core._EQ_(key_5, holder_1.dataset.shown)) {
holder_1.dataset.shown = key_5;
holder_1.replaceChildren();
append_BANG_(holder_1, squint_core.vector(((squint_core.truth_(((!("gist" === detail_4)) && (squint_core.get(n, "summary"))))) ? (el("p.atlas-summary", ({}), squint_core.get(n, "summary"))) : (null)), ((squint_core.truth_(squint_core.get(n, "revised"))) ? (el("p.atlas-revised", ({}), "Revised: ", squint_core.get(squint_core.get(n, "revised"), "note"))) : (null)), ((squint_core.truth_((() => {
const and_8_9 = squint_core.get(squint_core.deref(state), "format");
if (squint_core.truth_(and_8_9)) {
if (!squint_core._EQ_(kind_3, squint_core.get(squint_core.deref(state), "format"))) {
if (squint_core.truth_(kind_3)) {
return ("full" === detail_4)} else {
return kind_3}} else {
return false}} else {
return and_8_9};

})())) ? (el("p.atlas-note", ({}), "No ", squint_core.get(squint_core.deref(state), "format"), " here yet, so this is the ", kind_3, ". Ask for it with the dashed button above.")) : (null)), ((squint_core.truth_(tree.filled_QMARK_(n))) ? (null) : (el("p.atlas-note", ({}), "Only the gist exists so far. Ask to go deeper, and the rest is written.")))));
if (squint_core.truth_(((squint_core.truth_(kind_3)) ? (((!("interactive" === kind_3)) && (("full" === detail_4)))) : (kind_3)))) {
const rep_10 = squint_core.get(squint_core.get(n, "representations"), kind_3);
const box_11 = el("div.atlas-rep", ({"data-kind": kind_3}));
holder_1.append(box_11);
body.render_BANG_(box_11, squint_core.get(rep_10, "format"), squint_core.get(rep_10, "body"), `${focus??''}${"#"}${kind_3??''}`)};
answers_2.replaceChildren();
if (squint_core.truth_(((("full" === detail_4)) && (squint_core.seq(squint_core.get(n, "qa")))))) {
return answers_2.append(el("div.atlas-qa", ({}), el("h3", ({}), "Questions answered here"), squint_core.lazy((function* () {
for (let G__12 of squint_core.iterable(squint_core.map_indexed(squint_core.vector, squint_core.get(n, "qa")))) {
const vec___13_16 = G__12;
const i_17 = squint_core.nth(vec___13_16, 0, null);
const qa_18 = squint_core.nth(vec___13_16, 1, null);
yield (yield* (function* () {
const answer_19 = el("div", ({}));
body.render_BANG_(answer_19, squint_core.get(qa_18, "format"), squint_core.get(qa_18, "a"), `${focus??''}${"#qa"}${i_17??''}`);
return el("details", ({}), el("summary", ({}), squint_core.get(qa_18, "q")), answer_19);

})());
}
return null;

}))));
};
};

};
var draw_frames_BANG_ = function (focus, n) {
const file_1 = squint_core.get_in(n, ["representations", "interactive", "file"]);
if (squint_core.truth_(((squint_core.truth_(file_1)) ? (((("interactive" === shown_kind(n))) && (("full" === squint_core.get(squint_core.deref(state), "detail"))))) : (file_1)))) {
return frames.show_BANG_(region("atlas-frames"), focus, file_1, squint_core.get(n, "title"))} else {
return frames.hide_all_BANG_()};

};
var draw_focus_BANG_ = function (atlas, focus, p__31) {
const map___1_3 = p__31;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const actions_5 = map___1_4;
const expand_BANG__6 = squint_core.get(map___1_4, "expand!");
const go_link_BANG__7 = squint_core.get(map___1_4, "go-link!");
const n_8 = tree.node(atlas, focus);
fill_BANG_("atlas-focus-head", el("p.atlas-edge", ({}), ((("root" === squint_core.get(n_8, "edgeType"))) ? ("the whole") : (squint_core.get(n_8, "edgeType"))), ((squint_core.truth_(squint_core.seq(squint_core.get(n_8, "children")))) ? (`${" · children in "}${squint_core.get(n_8, "childOrder")??''}${" order"}`) : (null))), el("h2", ({"id": "atlas-title", "tabindex": "-1"}), squint_core.get(n_8, "title")), el("p.atlas-gist", ({}), squint_core.get(n_8, "gist")), chips(atlas, focus, n_8, actions_5));
draw_body_BANG_(focus, n_8);
draw_frames_BANG_(focus, n_8);
return fill_BANG_("atlas-focus-foot", ((squint_core.truth_(squint_core.seq(squint_core.get(n_8, "links")))) ? (el("p.atlas-links", ({}), "See also: ", squint_core.lazy((function* () {
for (let G__9 of squint_core.iterable(squint_core.get(n_8, "links"))) {
const link_10 = G__9;
const to_11 = tree.node(atlas, squint_core.get(link_10, "to"));
if (squint_core.truth_(to_11)) {
yield el("button", ({"type": "button", "onclick": (function () {
return go_link_BANG__7(squint_core.get(link_10, "to"));

}), "title": squint_core.get(to_11, "gist")}), squint_core.get(link_10, "type"), " → ", squint_core.get(to_11, "title"));}
}
return null;

})))) : (null)), ((squint_core.truth_(requests.awaiting_QMARK_(atlas, "expand", focus, null))) ? (el("button.atlas-expand", ({"type": "button", "disabled": true, "title": "Already asked; the answer appears here when it is ready"}), "Asked to go deeper …")) : (el("button.atlas-expand", ({"type": "button", "onclick": expand_BANG__6}), ((squint_core.truth_(tree.filled_QMARK_(n_8))) ? ("Go deeper here") : ("Write this node"))))));

};
var draw_neighbours_BANG_ = function (atlas, focus, actions) {
const left_1 = tree.sibling(atlas, focus, -1);
const right_2 = tree.sibling(atlas, focus, 1);
fill_BANG_("atlas-prev", ((squint_core.truth_(left_1)) ? (card(atlas, left_1, "← previous", actions)) : (null)));
fill_BANG_("atlas-next", ((squint_core.truth_(right_2)) ? (card(atlas, right_2, "next →", actions)) : (null)));
return fill_BANG_("atlas-children", ((squint_core.truth_(squint_core.seq(tree.children(atlas, focus)))) ? (squint_core.vector(el("h3", ({}), "Inside this"), el("div.atlas-cards", ({}), squint_core.lazy((function* () {
for (let G__3 of squint_core.iterable(tree.children(atlas, focus))) {
const c_4 = G__3;
yield card(atlas, c_4, null, actions);
}
return null;

}))))) : (null)));

};
var settings_note = function (settings) {
if (squint_core.truth_(settings)) {
return el("span.atlas-settings", ({}), "with ", settings);
};

};
var draw_settings_BANG_ = function (p__32) {
const map___1_3 = p__32;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const toggle_settings_BANG__5 = squint_core.get(map___1_4, "toggle-settings!");
const settings_6 = ((("comment" === region("atlas-compose-type").value)) ? (null) : (frames.shown_settings()));
const line_7 = region("atlas-compose-settings");
const left_out_QMARK__8 = squint_core.get(squint_core.deref(state), "without-settings");
if (squint_core.not(settings_6)) {
return line_7.replaceChildren()} else {
if (squint_core.truth_(line_7.hasChildNodes())) {
} else {
append_BANG_(line_7, squint_core.vector(el("span", ({})), el("button.atlas-inline", ({"type": "button", "onclick": toggle_settings_BANG__5}))))};
line_7.querySelector("span").textContent = ((squint_core.truth_(left_out_QMARK__8)) ? ("") : (`${"Sent along: "}${settings_6??''}${" "}`));
return line_7.querySelector("button").textContent = ((squint_core.truth_(left_out_QMARK__8)) ? ("Send your settings along") : ("leave out"));
};

};
var request_row = function (atlas, focus, r, p__33) {
const map___1_3 = p__33;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const go_BANG__5 = squint_core.get(map___1_4, "go!");
const map___6_8 = squint_core.get(r, "value");
const map___6_9 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___6_8))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___6_8))) ? (map___6_8) : (squint_core.seq_to_map_for_destructuring(map___6_8)))) : (map___6_8));
const type_10 = squint_core.get(map___6_9, "type");
const node_11 = squint_core.get(map___6_9, "node");
const kind_12 = squint_core.get(map___6_9, "kind");
const text_13 = squint_core.get(map___6_9, "text");
const settings_14 = squint_core.get(map___6_9, "settings");
const n_15 = ((squint_core.truth_(node_11)) ? (tree.node(atlas, node_11)) : (null));
return el(`${"li.atlas-request"}${((squint_core._EQ_(node_11, focus)) ? (".atlas-request-here") : (""))??''}`, ({"data-state": squint_core.get(r, "state"), "data-request": squint_core.get(r, "id")}), el("span.atlas-request-state", ({}), squint_core.get(r, "state")), el("span", ({}), squint_core.get(request_labels, type_10), ((squint_core.truth_(kind_12)) ? (`${" as "}${kind_12??''}`) : (null)), ((squint_core.truth_(text_13)) ? (`${": "}${text_13??''}`) : (null))), settings_note(settings_14), ((squint_core.truth_(((squint_core.truth_(n_15)) ? (!squint_core._EQ_(node_11, focus)) : (n_15)))) ? (el("button.atlas-inline", ({"type": "button", "onclick": (function () {
return go_BANG__5(node_11);

})}), "on ", squint_core.get(n_15, "title"))) : (null)), ((squint_core.truth_(squint_core.get(r, "note"))) ? (el("span.atlas-request-note", ({}), squint_core.get(r, "note"))) : (null)), squint_core.lazy((function* () {
for (let G__16 of squint_core.iterable(squint_core.get(r, "by"))) {
const target_17 = G__16;
const vec___18_21 = target_17.split("#");
const id_22 = squint_core.nth(vec___18_21, 0, null);
const by_kind_23 = squint_core.nth(vec___18_21, 1, null);
const to_24 = tree.node(atlas, id_22);
if (squint_core.truth_(to_24)) {
yield el("button.atlas-inline", ({"type": "button", "onclick": (function () {
return go_BANG__5(id_22, by_kind_23);

})}), "→ ", squint_core.get(to_24, "title"), ((squint_core.truth_(by_kind_23)) ? (`${" ("}${by_kind_23??''}${")"}`) : (null)));}
}
return null;

})));

};
var draw_requests_BANG_ = function (atlas, focus, p__34) {
const map___1_3 = p__34;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const actions_5 = map___1_4;
const remove_draft_BANG__6 = squint_core.get(map___1_4, "remove-draft!");
const send_round_BANG__7 = squint_core.get(map___1_4, "send-round!");
const drafts_8 = requests.drafts();
const rows_9 = requests.all(atlas);
fill_BANG_("atlas-drafts", ((squint_core.truth_(squint_core.seq(drafts_8))) ? (squint_core.vector(el("h3", ({}), "In this round, not sent yet"), el("ul", ({}), squint_core.lazy((function* () {
for (let G__10 of squint_core.iterable(drafts_8)) {
const d_11 = G__10;
const n_12 = tree.node(atlas, squint_core.get(d_11, "node"));
yield el("li.atlas-request", ({"data-state": "draft"}), el("span.atlas-request-state", ({}), "draft"), el("span", ({}), squint_core.get(request_labels, squint_core.get(d_11, "type")), ": ", squint_core.get(d_11, "text"), ((squint_core.truth_(n_12)) ? (`${" (on "}${squint_core.get(n_12, "title")??''}${")"}`) : (null))), settings_note(squint_core.get(d_11, "settings")), el("button.atlas-inline", ({"type": "button", "onclick": (function () {
return remove_draft_BANG__6(squint_core.get(d_11, "id"));

})}), "remove"));
}
return null;

}))), el("button.atlas-send", ({"type": "button", "onclick": send_round_BANG__7}), "Send round (", squint_core.count(drafts_8), ")"))) : (null)));
return fill_BANG_("atlas-sent", ((squint_core.truth_(squint_core.seq(rows_9))) ? (squint_core.vector(el("h3", ({}), "Requests and notes"), el("ul", ({}), squint_core.lazy((function* () {
for (let G__13 of squint_core.iterable(rows_9)) {
const r_14 = G__13;
yield request_row(atlas, focus, r_14, actions_5);
}
return null;

}))))) : (null)));

};
var draw_overview_BANG_ = function (atlas, focus, p__35) {
const map___1_3 = p__35;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const go_BANG__5 = squint_core.get(map___1_4, "go!");
const toggle_overview_BANG__6 = squint_core.get(map___1_4, "toggle-overview!");
const box_7 = region("atlas-overview");
const branch_8 = (function branch (id) {
const n_9 = tree.node(atlas, id);
return el("li", ({}), el(`${"button.atlas-overview-node"}${((squint_core._EQ_(id, focus)) ? (".atlas-here") : (""))??''}`, ({"type": "button", "onclick": (function () {
toggle_overview_BANG__6();
return go_BANG__5(id);

})}), el("strong", ({}), squint_core.get(n_9, "title")), " ", el("span", ({}), squint_core.get(n_9, "gist")), badge_new(atlas, id)), ((squint_core.truth_(squint_core.seq(squint_core.get(n_9, "children")))) ? (el("ul", ({}), squint_core.lazy((function* () {
for (let G__10 of squint_core.iterable(squint_core.get(n_9, "children"))) {
const c_11 = G__10;
yield branch(c_11);
}
return null;

})))) : (null)));

});
box_7.hidden = squint_core.not(squint_core.get(squint_core.deref(state), "overview"));
box_7.replaceChildren();
if (squint_core.truth_(squint_core.get(squint_core.deref(state), "overview"))) {
return append_BANG_(box_7, squint_core.vector(el("div.atlas-overview-head", ({}), el("h2", ({}), "The whole map"), el("button", ({"type": "button", "onclick": toggle_overview_BANG__6}), "Close")), el("ul.atlas-tree", ({}), branch_8(squint_core.get(atlas, "root")))));
};

};
var mount_BANG_ = function (p__36) {
const map___1_3 = p__36;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const actions_5 = map___1_4;
const compose_BANG__6 = squint_core.get(map___1_4, "compose!");
const composer_typed_BANG__7 = squint_core.get(map___1_4, "composer-typed!");
const text_8 = el("textarea", ({"id": "atlas-compose-text", "rows": "2", "aria-label": "Your question, flag or note", "placeholder": "Ask about this node, flag what is wrong or confusing, or leave yourself a note", "oninput": (function (_PERCENT_1) {
return composer_typed_BANG__7(_PERCENT_1.target.value);

})}));
text_8.value = st.stored("composer", "");
return append_BANG_(region("atlas"), squint_core.vector(el("header", ({"id": "atlas-head"})), el("p", ({"id": "atlas-empty", "hidden": true}), "The map is being drawn. Its outline appears here in a moment."), el("div", ({"id": "atlas-map", "hidden": true}), el("nav", ({"id": "atlas-crumbs", "aria-label": "Path from the whole"})), el("section", ({"id": "atlas-things-to-try"})), el("div.atlas-stage", ({}), el("aside", ({"id": "atlas-prev"})), el("main", ({"id": "atlas-focus"}), el("div", ({"id": "atlas-focus-head"})), el("div", ({"id": "atlas-body"})), el("div", ({"id": "atlas-frames"})), el("div", ({"id": "atlas-answers"})), el("div", ({"id": "atlas-focus-foot"}))), el("aside", ({"id": "atlas-next"}))), el("section", ({"id": "atlas-children"})), el("section", ({"id": "atlas-requests", "aria-label": "Requests"}), el("div.atlas-composer", ({}), el("select", ({"id": "atlas-compose-type", "aria-label": "Kind of input", "onchange": (function () {
return draw_settings_BANG_(actions_5);

})}), el("option", ({"value": "question"}), "Question (sent with the round)"), el("option", ({"value": "flag"}), "Flag: wrong or confusing (sent with the round)"), el("option", ({"value": "rerepresent"}), "Explain differently (sent now)"), el("option", ({"value": "comment"}), "Note to self (never sent)")), text_8, el("button", ({"type": "button", "id": "atlas-compose-add", "onclick": compose_BANG__6}), "Add")), el("p", ({"id": "atlas-compose-settings"})), el("div", ({"id": "atlas-drafts"})), el("div", ({"id": "atlas-sent"}))), el("p.atlas-keys", ({}), "Keys: arrows or h j k l move · n p read on and back · 1–8 or f format · + − detail · o overview · backspace back")), el("div", ({"id": "atlas-overview", "hidden": true}))));

};
var render_BANG_ = function (actions) {
const map___1_3 = squint_core.deref(state);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const atlas_5 = squint_core.get(map___1_4, "atlas");
const focus_6 = squint_core.get(map___1_4, "focus");
const drawn_QMARK__7 = squint_core.boolean$(((squint_core.truth_(atlas_5)) ? (((squint_core.truth_(focus_6)) ? (tree.node(atlas_5, focus_6)) : (focus_6))) : (atlas_5)));
region("atlas-empty").hidden = drawn_QMARK__7;
region("atlas-map").hidden = !drawn_QMARK__7;
if (squint_core.truth_(atlas_5)) {
draw_head_BANG_(atlas_5, actions)};
if (drawn_QMARK__7) {
draw_crumbs_BANG_(atlas_5, focus_6, actions);
draw_things_to_try_BANG_(atlas_5, focus_6, actions);
draw_focus_BANG_(atlas_5, focus_6, actions);
draw_neighbours_BANG_(atlas_5, focus_6, actions);
draw_settings_BANG_(actions);
draw_requests_BANG_(atlas_5, focus_6, actions);
return draw_overview_BANG_(atlas_5, focus_6, actions);
};

};

export { kinds, request_labels, el, ready_kinds, shown_kind, draw_settings_BANG_, mount_BANG_, render_BANG_ }
