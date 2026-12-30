import * as squint_core from '../squint-core.js';
import * as st from './state.mjs';
import * as atlas_DOT_state from './state.mjs';
import * as tree from './tree.mjs';
import * as atlas_DOT_tree from './tree.mjs';
var max_alive = 3;
var max_message_length = 16384;
var max_errors = 20;
var max_settings_length = 500;
var max_height = 6000;
var start_timeout_ms = 10000;
var error_kinds = (new Set (["js", "load", "viz", "explorable"]));
var alive = squint_core.atom([]);
var last_ask_id = squint_core.atom(0);
var saved_state = function (p__3) {
const map___1_3 = p__3;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const node_5 = squint_core.get(map___1_4, "node");
const file_6 = squint_core.get(map___1_4, "file");
const saved_7 = squint_core.get(st.stored("interactive-state", ({})), node_5);
if (squint_core._EQ_(file_6, squint_core.get(saved_7, "file"))) {
return squint_core.get(saved_7, "state");
};

};
var current_view_QMARK_ = function (p__4) {
const map___1_3 = p__4;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const node_5 = squint_core.get(map___1_4, "node");
const file_6 = squint_core.get(map___1_4, "file");
return squint_core._EQ_(file_6, squint_core.get(squint_core.get(squint_core.get(tree.node(squint_core.get(squint_core.deref(st.state), "atlas"), node_5), "representations"), "interactive"), "file"));

};
var save_state_BANG_ = function (p__5, state) {
const map___1_3 = p__5;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const frame_5 = map___1_4;
const node_6 = squint_core.get(map___1_4, "node");
const file_7 = squint_core.get(map___1_4, "file");
if (squint_core.truth_(current_view_QMARK_(frame_5))) {
return st.store_BANG_("interactive-state", squint_core.assoc(st.stored("interactive-state", ({})), node_6, ({"file": file_7, "state": state})));
};

};
var whole_settings = function (settings) {
if ((squint_core.count(settings) <= max_settings_length)) {
return settings} else {
const end_1 = settings.lastIndexOf(", ", (max_settings_length - 3));
if ((end_1 > 0)) {
return `${settings.slice(0, end_1)??''}${", …"}`} else {
return `${settings.slice(0, (max_settings_length - 1)).replace((new RegExp("[\\uD800-\\uDBFF]$")), "")??''}${"…"}`};
};

};
var shown_settings = function () {
const map___1_3 = squint_core.last(squint_core.deref(alive));
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const hidden_5 = squint_core.get(map___1_4, "hidden");
const settings_6 = squint_core.get(map___1_4, "settings");
if (squint_core.truth_(hidden_5)) {
return null} else {
return squint_core.not_empty(settings_6);
};

};
var settled_settings = function (limit_ms) {
const map___1_3 = squint_core.last(squint_core.deref(alive));
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const frame_5 = map___1_4;
const iframe_6 = squint_core.get(map___1_4, "iframe");
const hidden_7 = squint_core.get(map___1_4, "hidden");
const ready_8 = squint_core.get(map___1_4, "ready");
const asks_9 = squint_core.get(map___1_4, "asks");
if (squint_core.truth_(((squint_core.not(ready_8)) || (hidden_7)))) {
return Promise.resolve(shown_settings())} else {
return (new Promise((function (resolve) {
const id_10 = squint_core.swap_BANG_(last_ask_id, squint_core.inc);
const settle_BANG__11 = (function () {
asks_9.delete(id_10);
return resolve(squint_core.not_empty(squint_core.get(frame_5, "settings")));

});
asks_9.set(id_10, settle_BANG__11);
if (squint_core.truth_(limit_ms)) {
setTimeout(settle_BANG__11, limit_ms)};
return iframe_6.contentWindow.postMessage(({"hcFrame": "ask", "id": id_10}), "*");

})))};

};
var tell_host_BANG_ = function (p__6) {
const map___1_3 = p__6;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const frame_5 = map___1_4;
const iframe_6 = squint_core.get(map___1_4, "iframe");
const hidden_7 = squint_core.get(map___1_4, "hidden");
return iframe_6.contentWindow.postMessage(({"hcFrame": "host", "hidden": squint_core.boolean$(hidden_7), "state": saved_state(frame_5)}), "*");

};
var notice_BANG_ = function (p__7, text) {
const map___1_3 = p__7;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const box_5 = squint_core.get(map___1_4, "box");
const p_6 = box_5.querySelector(".atlas-note");
p_6.textContent = ((squint_core.truth_(text)) ? (text) : (""));
return p_6.hidden = (text == null);

};
var report_BANG_ = function (p__8, p__9) {
const map___1_5 = p__8;
const map___1_6 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_5))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_5))) ? (map___1_5) : (squint_core.seq_to_map_for_destructuring(map___1_5)))) : (map___1_5));
const frame_7 = map___1_6;
const file_8 = squint_core.get(map___1_6, "file");
const map___3_9 = p__9;
const map___3_10 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___3_9))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___3_9))) ? (map___3_9) : (squint_core.seq_to_map_for_destructuring(map___3_9)))) : (map___3_9));
const kind_11 = squint_core.get(map___3_10, "kind");
const message_12 = squint_core.get(map___3_10, "message");
if ((squint_core.get(frame_7, "errors") < max_errors)) {
frame_7.errors = (squint_core.get(frame_7, "errors") + 1);
notice_BANG_(frame_7, "Something in this interactive failed. The agent sees the error the next time it answers you.");
const temp__23314__auto___13 = (() => {
const G__10_14 = window.htmlChannel;
if ((G__10_14 == null)) {
return null} else {
return G__10_14.reportError};

})();
if (squint_core.truth_(temp__23314__auto___13)) {
const f_15 = temp__23314__auto___13;
return f_15(((squint_core.contains_QMARK_(error_kinds, kind_11)) ? (kind_11) : ("js")), `${message_12??''}`.slice(0, 2000), file_8);
};
};

};
var on_message_BANG_ = function (on_settings_BANG_, e) {
const temp__23314__auto___1 = squint_core.some((function (_PERCENT_1) {
if ((squint_core.get(_PERCENT_1, "iframe").contentWindow === e.source)) {
return _PERCENT_1;
};

}), squint_core.deref(alive));
if (squint_core.truth_(temp__23314__auto___1)) {
const frame_2 = temp__23314__auto___1;
const data_3 = e.data;
const length_4 = (() => {
try{
return squint_core.count(JSON.stringify(data_3));
}
catch(__5){
return Infinity;
}

})();
if (squint_core.truth_(((squint_core.truth_(data_3)) ? ((length_4 <= max_message_length)) : (data_3)))) {
const G__11_6 = data_3.hcFrame;
switch (G__11_6) {case "ready":
frame_2.ready = true;
if ((squint_core.get(frame_2, "errors") === 0)) {
notice_BANG_(frame_2, null)};
return tell_host_BANG_(frame_2);

break;
case "height":
if (squint_core.truth_(((squint_core.not(squint_core.get(frame_2, "hidden"))) && (Number.isFinite(data_3.height))))) {
return squint_core.get(frame_2, "iframe").style.height = `${Math.min(max_height, Math.max(40, data_3.height))??''}px`;
};

break;
case "state":
const settings_8 = data_3.settings;
frame_2.settings = ((squint_core.string_QMARK_(settings_8)) ? (whole_settings(settings_8)) : (null));
save_state_BANG_(frame_2, data_3.state);
return on_settings_BANG_();

break;
case "settled":
const temp__23314__auto___9 = squint_core.get(frame_2, "asks").get(data_3.id);
if (squint_core.truth_(temp__23314__auto___9)) {
const settle_BANG__10 = temp__23314__auto___9;
return settle_BANG__10();
};

break;
case "error":
return report_BANG_(frame_2, data_3);

break;
case "leave":
if (squint_core.truth_(squint_core.get(frame_2, "hidden"))) {
return null} else {
const G__12_11 = document.getElementById("atlas-title");
if ((G__12_11 == null)) {
return null} else {
return G__12_11.focus()};
};

break;
};
};
};

};
var set_hidden_BANG_ = function (frame, hidden) {
if (!squint_core._EQ_(hidden, squint_core.get(frame, "hidden"))) {
frame.hidden = hidden;
squint_core.get(frame, "box").hidden = hidden;
if (squint_core.truth_(squint_core.get(frame, "ready"))) {
return tell_host_BANG_(frame);
};
};

};
var open_BANG_ = function (region, node, file, title) {
const box_1 = document.createElement("div");
const note_2 = document.createElement("p");
const iframe_3 = document.createElement("iframe");
const frame_4 = ({"errors": 0, "ready": false, "iframe": iframe_3, "file": file, "box": box_1, "settings": null, "node": node, "hidden": false, "asks": (new Map())});
box_1.className = "atlas-frame";
note_2.className = "atlas-note";
note_2.hidden = true;
iframe_3.setAttribute("sandbox", "allow-scripts");
iframe_3.setAttribute("title", `${"Interactive: "}${title??''}`);
iframe_3.src = file;
box_1.append(note_2, iframe_3);
region.append(box_1);
setTimeout((function () {
if (squint_core.truth_(frame_4["ready"])) {
return null} else {
return notice_BANG_(frame_4, "This interactive didn't start. If html-channel was updated, restart its server and reload.");
};

}), start_timeout_ms);
return frame_4;

};
var show_BANG_ = function (region, node, file, title) {
const current_1 = squint_core.last(squint_core.deref(alive));
if (squint_core.truth_(((squint_core.truth_(current_1)) ? (((squint_core._EQ_(file, squint_core.get(current_1, "file"))) && (squint_core.not(squint_core.get(current_1, "hidden"))))) : (current_1)))) {
return null} else {
const frame_2 = (() => {
const or_3_4 = squint_core.some((function (_PERCENT_1) {
if (squint_core._EQ_(file, squint_core.get(_PERCENT_1, "file"))) {
return _PERCENT_1;
};

}), squint_core.deref(alive));
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
return open_BANG_(region, node, file, title)};

})();
squint_core.swap_BANG_(alive, (function (frames) {
return frames.filter((function (_PERCENT_1) {
return !squint_core._EQ_(file, squint_core.get(_PERCENT_1, "file"));

})).concat([frame_2]);

}));
while ((squint_core.count(squint_core.deref(alive)) > max_alive)) { 
squint_core.get(squint_core.first(squint_core.deref(alive)), "box").remove();
squint_core.swap_BANG_(alive, (function (_PERCENT_1) {
return _PERCENT_1.slice(1);

}))
};
for (let G__5 of squint_core.iterable(squint_core.deref(alive))) {
const f_6 = G__5;
set_hidden_BANG_(f_6, !squint_core._EQ_(file, squint_core.get(f_6, "file")))
}
return null;
};

};
var hide_all_BANG_ = function () {
for (let G__1 of squint_core.iterable(squint_core.deref(alive))) {
const f_2 = G__1;
set_hidden_BANG_(f_2, true)
}
return null;

};
var listen_BANG_ = function (on_settings_BANG_) {
return window.addEventListener("message", (function (_PERCENT_1) {
return on_message_BANG_(on_settings_BANG_, _PERCENT_1);

}));

};

export { max_settings_length, show_BANG_, max_message_length, max_errors, shown_settings, max_alive, last_ask_id, error_kinds, settled_settings, hide_all_BANG_, start_timeout_ms, alive, listen_BANG_, max_height }
