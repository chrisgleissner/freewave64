const form = document.getElementById("watch-form");
const field = document.getElementById("video");
const status = document.getElementById("status");
const player = document.getElementById("player");
const validId = /^[a-zA-Z0-9_-]{11}$/;

function videoId(value) {
    if (validId.test(value)) return value;
    try {
        const url = new URL(value);
        if (url.protocol !== "https:" && url.protocol !== "http:") return "";
        const [, route, id] = url.pathname.split("/");
        if (url.hostname === "youtu.be") return route;
        if (["youtube.com", "www.youtube.com", "m.youtube.com",
             "www.youtube-nocookie.com"].includes(url.hostname)) {
            if (route === "watch") return url.searchParams.get("v") || "";
            if (["embed", "shorts", "live"].includes(route)) return id || "";
        }
    } catch {
        return "";
    }
    return "";
}

function showPlayer(id, autoplay = false) {
    const frame = document.createElement("iframe");
    frame.src = "https://www.youtube-nocookie.com/embed/" + id + (autoplay ? "?autoplay=1" : "");
    frame.title = "YouTube video player";
    frame.allow = "autoplay; encrypted-media; fullscreen; picture-in-picture";
    frame.allowFullscreen = true;
    player.replaceChildren(frame);
    status.textContent = "";
    player.scrollIntoView({block: "nearest"});
}

form.addEventListener("submit", event => {
    event.preventDefault();
    const id = videoId(field.value.trim());
    if (!validId.test(id)) {
        status.textContent = "Enter a YouTube link or an 11-character video ID.";
        return;
    }
    showPlayer(id);
});

document.getElementById("video-search").addEventListener("submit", event => {
    event.preventDefault();
    const query = document.getElementById("video-query").value.trim();
    if (!query) return;
    const url = new URL("https://www.google.com/search");
    url.searchParams.set("q", "site:youtube.com/watch " + query);
    window.location.assign(url);
});

const params = new URLSearchParams(window.location.search);
const requestedId = params.get("v");
if (validId.test(requestedId || "")) {
    field.value = requestedId;
    showPlayer(requestedId, params.get("play") === "1");
}
