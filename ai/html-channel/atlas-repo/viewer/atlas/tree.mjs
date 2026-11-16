import * as squint_core from '../squint-core.js';
var node = function (atlas, id) {
return squint_core.get(squint_core.get(atlas, "nodes"), id);

};
var parent_id = function (id) {
const i_1 = id.lastIndexOf(".");
if ((i_1 > 0)) {
return id.slice(0, i_1);
};

};
var children = function (atlas, id) {
const or_1_2 = squint_core.get(node(atlas, id), "children");
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return []};

};
var siblings = function (atlas, id) {
const temp__23255__auto___1 = parent_id(id);
if (squint_core.truth_(temp__23255__auto___1)) {
const p_2 = temp__23255__auto___1;
return children(atlas, p_2);
} else {
return [id]};

};
var sibling = function (atlas, id, step) {
const s_1 = siblings(atlas, id);
return squint_core.get(s_1, (s_1.indexOf(id) + step));

};
var path = function (id) {
let at_1 = id;
let acc_2 = [];
while(true){
if (squint_core.truth_(at_1)) {
let G__3 = parent_id(at_1);
let G__4 = [at_1].concat(acc_2);
at_1 = G__3;
acc_2 = G__4;
continue;
} else {
return acc_2};
;break;
}
;

};
var reading_order = function (atlas) {
const acc_1 = [];
const walk_2 = (function walk (id) {
acc_1.push(id);
for (let G__3 of squint_core.iterable(children(atlas, id))) {
const c_4 = G__3;
walk(c_4)
}
return null;

});
if (squint_core.truth_(squint_core.get(atlas, "root"))) {
walk_2(squint_core.get(atlas, "root"))};
return acc_1;

};
var filled_QMARK_ = function (n) {
return !(squint_core.get(n, "summary") == null);

};

export { node, parent_id, children, siblings, sibling, path, reading_order, filled_QMARK_ }
