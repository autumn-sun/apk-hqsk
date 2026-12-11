(() => {
    if (window.__globalRecipeNavigationInstalled) return;
    window.__globalRecipeNavigationInstalled = true;

    const origin = "https://static.yuyongcompany.com";
    const recipes = origin + "/app/recipe/app-common-v10001/";
    const agreements = origin + "/app/public/html/shyy/";
    const routes = new Map([
        ["/pages/search/index", [recipes + "search.html", ["search"]]],
        ["/pages/detail/index", [recipes + "detail.html", ["id"]]],
        ["/pages/mine/collect", [recipes + "collect.html", []]],
        ["/pages/mine/history", [recipes + "history.html", []]],
        ["/pages/mine/car", [recipes + "car.html", []]],
        ["/pages/mine/user", [agreements + "UserAgreement.html", []]],
        ["/pages/mine/privacy", [agreements + "PrivacyAgreement.html", ["appName", "appId"]]]
    ]);

    function navigateTo(options) {
        const target = typeof options === "string" ? options : options?.url;
        if (typeof target !== "string") return;
        const queryStart = target.indexOf("?");
        const key = queryStart === -1 ? target : target.slice(0, queryStart);
        const route = routes.get(key);
        if (!route) return;

        const [page, allowedParams] = route;
        const destination = new URL(page);
        const params = new URLSearchParams(queryStart === -1 ? "" : target.slice(queryStart + 1));
        for (const name of allowedParams) {
            if (params.has(name)) destination.searchParams.set(name, params.get(name));
        }
        destination.searchParams.set("appName", "指尖厨神谱");
        destination.searchParams.set("appId", "1000");
        window.location.assign(destination.href);
    }

    const api = window.uni || (window.uni = {});
    api.navigateTo = navigateTo;
    if (api.webView && api.webView !== api) api.webView.navigateTo = navigateTo;

    // When the site's own web script already announced readiness, its listeners ran.
    if (!window.UniAppJSBridge) {
        window.UniAppJSBridge = true;
        document.dispatchEvent(new CustomEvent("UniAppJSBridgeReady", {
            bubbles: true,
            cancelable: true
        }));
    }
})();
