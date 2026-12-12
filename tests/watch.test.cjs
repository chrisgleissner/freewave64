const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { test } = require("node:test");
const path = require("node:path");
const { runInNewContext } = require("node:vm");

const script = readFileSync(path.join(__dirname, "../docs/watch.js"), "utf8");
const ID = "aqz-KE-bpKQ";

function viewer(search = "") {
    const elements = new Map();
    let navigation;
    const element = key => {
        if (!elements.has(key)) elements.set(key, {
            value: "",
            textContent: "",
            addEventListener(name, handler) { this[name] = handler; },
            replaceChildren(child) { this.child = child; },
            scrollIntoView() {}
        });
        return elements.get(key);
    };
    runInNewContext(script, {
        URL,
        URLSearchParams,
        document: { getElementById: element, createElement: () => ({}) },
        window: { location: { search, assign(url) { navigation = url; } }}
    });
    return { element, navigation: () => navigation };
}

const event = { preventDefault() {} };

test("linked video loads the official player and allows fullscreen", () => {
    const page = viewer("?v=" + ID);
    const iframe = page.element("player").child;
    assert.equal(iframe.src, "https://www.youtube-nocookie.com/embed/" + ID);
    assert.equal(iframe.allowFullscreen, true);
});

test("voice playback may request autoplay for an explicitly selected video", () => {
    const page = viewer("?v=" + ID + "&play=1");
    assert.match(page.element("player").child.src, /\?autoplay=1$/);
});

test("viewer accepts a short YouTube link and rejects an impostor host", () => {
    const page = viewer();
    page.element("video").value = "https://youtu.be.example/" + ID;
    page.element("watch-form").submit(event);
    assert.equal(page.element("player").child, undefined);
    page.element("video").value = "https://youtu.be/" + ID;
    page.element("watch-form").submit(event);
    assert.match(page.element("player").child.src, /youtube-nocookie\.com\/embed\//);
});

test("search opens Google results for YouTube videos", () => {
    const page = viewer();
    page.element("video-query").value = "fix a tap";
    page.element("video-search").submit(event);
    assert.equal(page.navigation().hostname, "www.google.com");
    assert.equal(page.navigation().searchParams.get("q"), "site:youtube.com/watch fix a tap");
});
