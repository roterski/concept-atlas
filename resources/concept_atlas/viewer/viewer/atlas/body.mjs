import * as squint_core from '../squint-core.js';
var purify_config = ({"ALLOW_DATA_ATTR": false, "ADD_ATTR": ["data-viz"], "FORBID_TAGS": ["style", "form", "input", "button", "textarea", "select", "iframe", "object", "embed", "link", "meta", "base"]});
var local_reference_QMARK_ = function (url) {
const or_1_2 = url.startsWith("#");
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return url.startsWith("data:")};

};
var drop_external_resources_BANG_ = function (el) {
if (squint_core.truth_(el.hasAttribute("src"))) {
if (squint_core.truth_(el.getAttribute("src").startsWith("data:"))) {
} else {
el.removeAttribute("src")}};
for (let G__1 of squint_core.iterable(["srcset", "poster"])) {
const attr_2 = G__1;
el.removeAttribute(attr_2)
};
if (("A" === el.tagName)) {
if (squint_core.truth_(el.hasAttribute("href"))) {
el.setAttribute("target", "_blank");
return el.setAttribute("rel", "noopener noreferrer");
}} else {
for (let G__3 of squint_core.iterable(["href", "xlink:href"])) {
const attr_4 = G__3;
if (squint_core.truth_((() => {
const and_5_6 = el.hasAttribute(attr_4);
if (squint_core.truth_(and_5_6)) {
return squint_core.not(local_reference_QMARK_(el.getAttribute(attr_4)))} else {
return and_5_6};

})())) {
el.removeAttribute(attr_4)}
}
return null};

};
var hooked = squint_core.atom(false);
var sanitize = function (html) {
const temp__23314__auto___1 = window.DOMPurify;
if (squint_core.truth_(temp__23314__auto___1)) {
const purify_2 = temp__23314__auto___1;
if (squint_core.truth_(squint_core.deref(hooked))) {
} else {
purify_2.addHook("afterSanitizeAttributes", drop_external_resources_BANG_);
squint_core.reset_BANG_(hooked, true)};
return purify_2.sanitize(html, purify_config);
};

};
var markup = function (format, text) {
if (("markdown" === format)) {
const temp__23314__auto___1 = window.marked;
if (squint_core.truth_(temp__23314__auto___1)) {
const marked_2 = temp__23314__auto___1;
return marked_2.parse(text);
};
} else {
return text};

};
var report_BANG_ = function (message, source) {
const temp__23314__auto___1 = (() => {
const G__1_2 = window.htmlChannel;
if ((G__1_2 == null)) {
return null} else {
return G__1_2.reportError};

})();
if (squint_core.truth_(temp__23314__auto___1)) {
const f_3 = temp__23314__auto___1;
return f_3("viz", message, source);
};

};
var notice_BANG_ = function (block, text) {
const n_1 = document.createElement("div");
n_1.className = "hc-viz-error";
n_1.textContent = text;
return block.after(n_1);

};
var failed_BANG_ = function (block, lib, source, message) {
const text_1 = `${lib??''}${" in "}${source??''}${": "}${message??''}`;
notice_BANG_(block, text_1);
return report_BANG_(text_1, source);

};
var fences__GT_blocks_BANG_ = function (root) {
for (let G__1 of squint_core.iterable([["mermaid", "mermaid"], ["math", "katex"]])) {
const vec___2_5 = G__1;
const lang_6 = squint_core.nth(vec___2_5, 0, null);
const lib_7 = squint_core.nth(vec___2_5, 1, null);
for (let G__8 of squint_core.iterable(root.querySelectorAll(`${"pre > code.language-"}${lang_6??''}`))) {
const code_9 = G__8;
const pre_10 = code_9.parentElement;
pre_10.dataset.viz = lib_7;
pre_10.textContent = code_9.textContent
}
}
return null;

};
var diagram_count = squint_core.atom(0);
var render_mermaid_BANG_ = async function (blocks, source) {
try{
const adapter_1 = (await import("/_kit/viz/mermaid.mjs"));
const mermaid_2 = (await adapter_1.ready_BANG_());
for (let G__3 of squint_core.iterable(blocks)) {
const pre_4 = G__3;
try{
const map___5_7 = (await mermaid_2.render(`atlas-diagram-${squint_core.swap_BANG_(diagram_count, squint_core.inc)??''}`, pre_4.textContent));
const map___5_8 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___5_7))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___5_7))) ? (map___5_7) : (squint_core.seq_to_map_for_destructuring(map___5_7)))) : (map___5_7));
const svg_9 = squint_core.get(map___5_8, "svg");
const holder_10 = document.createElement("div");
holder_10.className = "hc-viz";
holder_10.innerHTML = svg_9;
pre_4.after(holder_10);
pre_4.hidden = true}
catch(e_11){
failed_BANG_(pre_4, "mermaid", source, `${(await (async () => {
const or_12_13 = e_11.message;
if (squint_core.truth_(or_12_13)) {
return or_12_13} else {
return e_11};

})())??''}`.trim())}

}
return null;
}
catch(e_14){
for (let G__15 of squint_core.iterable(blocks)) {
const pre_16 = G__15;
failed_BANG_(pre_16, "mermaid", source, `${"the renderer didn't load: "}${e_14.message??''}`)
}
return null;
}
;

};
var render_katex_BANG_ = async function (blocks, source) {
try{
const adapter_1 = (await import("/_kit/viz/katex.mjs"));
return (await adapter_1.render_BANG_(blocks, (function (block, _, message) {
return failed_BANG_(block, "katex", source, message);

})));
}
catch(e_2){
for (let G__3 of squint_core.iterable(blocks)) {
const b_4 = G__3;
failed_BANG_(b_4, "katex", source, `${"the renderer didn't load: "}${e_2.message??''}`)
}
return null;
}
;

};
var render_BANG_ = function (container, format, text, source) {
container.classList.add("atlas-agent-content");
const clean_1 = (() => {
const G__2_2 = markup(format, text);
if ((G__2_2 == null)) {
return null} else {
return sanitize(G__2_2)};

})();
if ((clean_1 == null)) {
container.classList.add("atlas-plain");
return container.textContent = text;
} else {
container.innerHTML = clean_1;
fences__GT_blocks_BANG_(container);
const of_3 = (function (lib) {
return Array.from(container.querySelectorAll(`${"[data-viz=\""}${lib??''}${"\"]"}`));

});
const mermaid_4 = of_3("mermaid");
const katex_5 = of_3("katex");
if (squint_core.truth_(squint_core.seq(mermaid_4))) {
render_mermaid_BANG_(mermaid_4, source)};
if (squint_core.truth_(squint_core.seq(katex_5))) {
return render_katex_BANG_(katex_5, source);
};
};

};

export { render_mermaid_BANG_, render_katex_BANG_, render_BANG_ }
