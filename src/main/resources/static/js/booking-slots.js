(function () {
    "use strict";

    function cacheBaseLabels(selectEl) {
        Array.from(selectEl.options).forEach(function (option) {
            if (option.value && !option.dataset.baseLabel) {
                option.dataset.baseLabel = option.textContent.trim();
            }
        });
    }

    function resetOptions(selectEl) {
        Array.from(selectEl.options).forEach(function (option) {
            if (!option.value) {
                return;
            }
            option.disabled = false;
            if (option.dataset.baseLabel) {
                option.textContent = option.dataset.baseLabel;
            }
        });
    }

    function applyUnavailableSlots(selectEl, payload, occupiedSuffix, pastSuffix, clearInvalidSelection) {
        var occupied = new Set(Array.isArray(payload.occupied) ? payload.occupied : []);
        var past = new Set(Array.isArray(payload.past) ? payload.past : []);

        Array.from(selectEl.options).forEach(function (option) {
            if (!option.value) {
                return;
            }
            var baseLabel = option.dataset.baseLabel || option.textContent.trim();
            if (occupied.has(option.value)) {
                option.disabled = true;
                option.textContent = baseLabel + " " + occupiedSuffix;
            } else if (past.has(option.value)) {
                option.disabled = true;
                option.textContent = baseLabel + " " + pastSuffix;
            } else {
                option.disabled = false;
                option.textContent = baseLabel;
            }
        });

        if (clearInvalidSelection && selectEl.value) {
            var selectedOption = selectEl.options[selectEl.selectedIndex];
            if (selectedOption && selectedOption.disabled) {
                selectEl.value = "";
            }
        }
    }

    function createSlotFetcher(endpointUrl) {
        var requestTokens = new WeakMap();
        return function refreshSelect(selectEl, consultantId, dateValue, occupiedSuffix, pastSuffix, clearSelection) {
            if (!consultantId || !dateValue) {
                resetOptions(selectEl);
                return;
            }
            var nextToken = (requestTokens.get(selectEl) || 0) + 1;
            requestTokens.set(selectEl, nextToken);

            var query = new URLSearchParams({
                consultantId: String(consultantId),
                date: String(dateValue)
            });

            fetch(endpointUrl + "?" + query.toString(), {
                credentials: "same-origin",
                headers: { "Accept": "application/json" }
            })
                .then(function (response) {
                    if (!response.ok) {
                        return null;
                    }
                    return response.json();
                })
                .then(function (data) {
                    if (!data || requestTokens.get(selectEl) !== nextToken) {
                        return;
                    }
                    applyUnavailableSlots(selectEl, data, occupiedSuffix, pastSuffix, clearSelection);
                })
                .catch(function () {
                    // Progressive enhancement: server-side validation enforces slot rules on submit.
                });
        };
    }

    function initSingleBookingForm(form) {
        var endpointUrl = form.dataset.occupiedSlotsUrl;
        var occupiedSuffix = form.dataset.occupiedSuffix || "(Đã kín)";
        var pastSuffix = form.dataset.pastSuffix || "(Đã qua giờ)";
        var consultantSelect = form.querySelector("[data-slot-consultant]");
        var dateInput = form.querySelector("[data-slot-date]");
        var timeSelect = form.querySelector("[data-slot-time]");
        if (!endpointUrl || !consultantSelect || !dateInput || !timeSelect) {
            return;
        }

        cacheBaseLabels(timeSelect);
        var refresh = createSlotFetcher(endpointUrl);

        function update(clearSelection) {
            refresh(timeSelect, consultantSelect.value, dateInput.value, occupiedSuffix, pastSuffix, clearSelection);
        }

        consultantSelect.addEventListener("change", function () { update(true); });
        dateInput.addEventListener("change", function () { update(true); });
        update(false);
    }

    function initCheckoutForm(form) {
        var endpointUrl = form.dataset.occupiedSlotsUrl;
        var occupiedSuffix = form.dataset.occupiedSuffix || "(Đã kín)";
        var pastSuffix = form.dataset.pastSuffix || "(Đã qua giờ)";
        var itemCards = form.querySelectorAll("[data-slot-item]");
        if (!endpointUrl || itemCards.length === 0) {
            return;
        }

        var refresh = createSlotFetcher(endpointUrl);
        itemCards.forEach(function (card) {
            var consultantId = card.dataset.consultantId;
            var dateInput = card.querySelector("[data-slot-date]");
            var timeSelect = card.querySelector("[data-slot-time]");
            if (!consultantId || !dateInput || !timeSelect) {
                return;
            }
            cacheBaseLabels(timeSelect);
            function update(clearSelection) {
                refresh(timeSelect, consultantId, dateInput.value, occupiedSuffix, pastSuffix, clearSelection);
            }
            dateInput.addEventListener("change", function () { update(true); });
            update(false);
        });
    }

    document.addEventListener("DOMContentLoaded", function () {
        document.querySelectorAll("form[data-occupied-slots-url]").forEach(function (form) {
            if (form.querySelector("[data-slot-item]")) {
                initCheckoutForm(form);
            } else {
                initSingleBookingForm(form);
            }
        });
    });
})();
