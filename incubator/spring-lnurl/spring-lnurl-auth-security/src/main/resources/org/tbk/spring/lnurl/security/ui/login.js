/*
 * Script of the default lnurl-auth login page. Configured by the data attributes of the element "lnurl-auth".
 *
 * Migrates the session once the event "authenticated" arrives, and polls the session endpoint as fallback.
 */
(function () {
    'use strict';

    const root = document.getElementById('lnurl-auth');
    if (!root || !root.dataset.sessionMigrationUrl) {
        return;
    }

    // all values are rendered by the server
    const config = {
        loginUrl: root.dataset.loginUrl,
        sessionMigrationUrl: root.dataset.sessionMigrationUrl,
        sessionEventsUrl: root.dataset.sessionEventsUrl,
        initialDelay: Number(root.dataset.initialDelay),
        pollingInterval: Number(root.dataset.pollingInterval),
        maxAttempts: Number(root.dataset.maxAttempts)
    };

    // the server responds with '{"status": "OK", "headers": {"location": "..."}}' once the session is migrated
    function parseTargetUrl(responseText) {
        try {
            const body = JSON.parse(responseText);
            const success = body && body.status === 'OK' && body.headers && body.headers.location;
            return success ? body.headers.location : null;
        } catch (e) {
            return null;
        }
    }

    // resolves with the target url if the session has been migrated - rejects otherwise
    function migrateSession() {
        return new Promise(function (resolve, reject) {
            const request = new XMLHttpRequest();
            request.open('GET', config.sessionMigrationUrl);
            request.setRequestHeader('Accept', 'application/json');
            // a hanging request must not stop polling
            request.timeout = 10000;
            request.onload = function () {
                const targetUrl = request.status === 200 ? parseTargetUrl(request.responseText) : null;
                if (targetUrl) {
                    resolve(targetUrl);
                } else {
                    reject(new Error('Session not migrated (yet): ' + request.status));
                }
            };
            request.onerror = request.ontimeout = request.onabort = function () {
                reject(new Error('Request failed'));
            };
            request.send();
        });
    }

    // a session must only be migrated by one request at a time: polling and the event share the pending attempt
    let pendingMigration = null;
    let navigating = false;

    // resolves with true if the browser navigates to the target url, false otherwise
    function tryMigrateSession() {
        if (navigating) {
            return Promise.resolve(true);
        }
        if (!pendingMigration) {
            pendingMigration = migrateSession().then(function (targetUrl) {
                navigating = true;
                window.location.assign(targetUrl);
                closeEventSource();
                return true;
            }, function () {
                return false;
            }).then(function (result) {
                pendingMigration = null;
                return result;
            });
        }
        return pendingMigration;
    }

    let eventSource = null;

    function closeEventSource() {
        if (eventSource) {
            eventSource.close();
            eventSource = null;
        }
    }

    // e.g. the EventSource of HtmlUnit is a stub without 'close' that never connects
    function isEventSourceSupported() {
        return typeof window.EventSource === 'function' && typeof window.EventSource.prototype.close === 'function';
    }

    function listenForAuthentication() {
        if (!config.sessionEventsUrl || !isEventSourceSupported()) {
            return;
        }
        eventSource = new EventSource(config.sessionEventsUrl);
        eventSource.addEventListener('authenticated', function () {
            closeEventSource();
            // polling retries if the session cannot be migrated
            tryMigrateSession();
        });
    }

    function showTimeout() {
        closeEventSource();
        document.getElementById('lnurl-auth-waiting').hidden = true;
        document.getElementById('lnurl-auth-timeout').hidden = false;
    }

    function poll(attempt) {
        if (attempt >= config.maxAttempts) {
            showTimeout();
            return;
        }
        tryMigrateSession().then(function (navigatingToTarget) {
            if (!navigatingToTarget) {
                window.setTimeout(function () {
                    poll(attempt + 1);
                }, config.pollingInterval);
            }
        });
    }

    // `navigator.clipboard` is not available on sites served over plain http (e.g. onion services)
    // and can be denied (e.g. in iframes) - fall back to copying the selected text of the input field
    function copyToClipboard(inputField) {
        if (navigator.clipboard) {
            return navigator.clipboard.writeText(inputField.value).catch(function () {
                return copySelection(inputField);
            });
        }
        return copySelection(inputField);
    }

    function copySelection(inputField) {
        return new Promise(function (resolve, reject) {
            inputField.select();
            const success = document.execCommand && document.execCommand('copy');
            inputField.blur();
            if (success) {
                resolve();
            } else {
                reject(new Error('Cannot copy value to clipboard'));
            }
        });
    }

    const copyButton = document.getElementById('lnurl-auth-copy-button');
    const copyButtonText = copyButton.textContent;
    copyButton.addEventListener('click', function () {
        copyToClipboard(document.getElementById('lnurl-auth-lnurl-input')).then(function () {
            copyButton.textContent = 'copied';
            window.setTimeout(function () {
                copyButton.textContent = copyButtonText;
            }, 1500);
        }, function (error) {
            console.warn(error);
        });
    });

    // load a new challenge - without query parameters, as a previous error or logout message is outdated
    document.getElementById('lnurl-auth-reload-button').addEventListener('click', function () {
        window.location.assign(config.loginUrl);
    });

    listenForAuthentication();

    window.setTimeout(function () {
        poll(0);
    }, config.initialDelay);
})();
