/*
 * Replaces the EventSource of HtmlUnit, which is a stub that never connects.
 * Tests send events to the page with `window.fakeEventSources[i].emit(type)`.
 */
window.fakeEventSources = [];
window.EventSource = function (url) {
    this.url = url;
    this.closed = false;
    this.listeners = {};
    window.fakeEventSources.push(this);
};
window.EventSource.prototype.addEventListener = function (type, listener) {
    (this.listeners[type] = this.listeners[type] || []).push(listener);
};
window.EventSource.prototype.close = function () {
    this.closed = true;
};
window.EventSource.prototype.emit = function (type) {
    (this.listeners[type] || []).forEach(function (listener) {
        listener({type: type, data: '{}'});
    });
};
