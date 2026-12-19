'use strict';
/* Dùng chung cho các trang back-office: gọi API, danh sách, form trong modal, lỗi tại chỗ.
   Dùng $, $$, esc, money, toast của ui.js và postJson của main.js. */

const BO = (() => {
    const MESSAGES = {
        401: 'Phiên đăng nhập đã hết, hãy tải lại trang.',
        403: 'Bạn không có quyền thực hiện thao tác này, hoặc phiên đăng nhập đã hết. Hãy tải lại trang hoặc đăng nhập lại.',
        404: 'Máy chủ chưa có chức năng hoặc dữ liệu này (404).'
    };
    // Lỗi của API mình có errorCode và message tiếng Việt; lỗi của Spring Security hay /error chỉ có chữ tiếng Anh ("Forbidden"), nên dùng câu mặc định.
    const fail = (status, data) => Object.assign(
        new Error((data?.errorCode && data?.message) || MESSAGES[status] || data?.message || `Máy chủ báo lỗi (${status}).`), { status, data });

    async function parse(res) {
        const data = res.headers.get('Content-Type')?.includes('json') ? await res.json() : null;
        if (res.redirected) throw fail(401);
        if (!res.ok) throw fail(res.status, data);
        // Mọi API trả JSON; thiếu JSON nghĩa là không phải câu trả lời của API (vd. trang đăng nhập).
        if (data === null) throw fail(res.status, { message: 'Máy chủ không trả dữ liệu.' });
        return data;
    }
    const offline = (e) => { throw e.status ? e : fail(0, { message: 'Không kết nối được máy chủ.' }); };

    const get = (url) => fetch(url, { headers: { Accept: 'application/json' } }).then(parse).catch(offline);
    const send = (url, body, method = 'POST') => postJson(url, body, method)
        .then((d) => { if (d === null) throw fail(200, { message: 'Máy chủ không trả dữ liệu.' }); return d; })
        .catch((e) => { if (!e.status) offline(e); throw fail(e.status, e.data); });
    function upload(url, formData) {
        const token = $('meta[name="_csrf"]')?.content, header = $('meta[name="_csrf_header"]')?.content;
        return fetch(url, { method: 'POST', body: formData, headers: token && header ? { [header]: token } : {} })
            .then(parse).catch(offline);
    }

    /* ---------------- Định dạng ---------------- */
    const num = (n) => new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 3 }).format(n ?? 0);
    const kg = (n) => `${num(n)} kg`;
    // Chuỗi yyyy-MM-dd cắt trực tiếp để không lệch ngày theo múi giờ.
    const date = (v) => v ? String(v).slice(0, 10).split('-').reverse().join('/') : '';
    const today = () => new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' });
    const badge = (text, kind) => `<span class="badge ${kind ? 'badge-' + kind : ''}">${esc(text)}</span>`;
    const params = () => new URLSearchParams(location.search);
    function setParam(key, value) {
        const url = new URL(location.href);
        value ? url.searchParams.set(key, value) : url.searchParams.delete(key);
        history.replaceState(null, '', url);
    }

    /* ---------------- Trạng thái tải, rỗng, lỗi ---------------- */
    // Chạy load() rồi render(data) vào host; lỗi thì hiện lý do và nút Thử lại.
    // Mỗi vùng chỉ nhận câu trả lời của lần tải mới nhất: câu trả lời cũ về muộn bị bỏ.
    function clear(host, html) {
        host.boSeq = (host.boSeq || 0) + 1;
        host.innerHTML = html;
        return host.boSeq;
    }
    async function view(host, load, render) {
        const seq = clear(host, '<div class="empty-state">Đang tải...</div>');
        try {
            const data = await load();
            if (seq === host.boSeq) await render(data);
        } catch (e) {
            if (seq !== host.boSeq) return;
            if (!e.status && e.status !== 0) console.error(e);
            host.innerHTML = `<div class="empty-state"><p role="alert">${esc(e.message)}</p>
                <button class="btn btn-outline" type="button">Thử lại</button></div>`;
            $('button', host).onclick = () => view(host, load, render);
        }
    }

    // Bảng có lọc (giữ trên URL) và phân trang. filters: [{name, html, test(item, value)}].
    function list(host, { heads, load, row, filters = [], empty = 'Không có dữ liệu phù hợp.', size = 8, pageKey = 'trang' }) {
        host.innerHTML = `<div class="toolbar">${filters.map((f) => f.html).join('')}<span class="spacer"></span><span class="muted small" data-count></span></div>
            <div class="card"><div class="table-wrap"><table class="data-table">
            <thead><tr>${heads.map((h) => `<th>${h}</th>`).join('')}</tr></thead><tbody></tbody></table></div>
            <div class="pagination"></div></div>`;
        const body = $('tbody', host), pager = $('.pagination', host), count = $('[data-count]', host);
        let items = [], page = Number(params().get(pageKey)) || 1;
        const message = (html) => {
            body.innerHTML = `<tr><td colspan="${heads.length}" class="empty-state">${html}</td></tr>`;
            pager.innerHTML = ''; count.textContent = '';
        };
        const control = (f) => $(`[name="${f.name}"]`, host);

        function draw() {
            const rows = items.filter((x) => filters.every((f) => !control(f).value || f.test(x, control(f).value)));
            if (!rows.length) return message(esc(empty));
            const pages = Math.ceil(rows.length / size);
            page = Math.min(Math.max(1, page), pages);
            count.textContent = `${rows.length} dòng`;
            body.innerHTML = rows.slice((page - 1) * size, page * size).map(row).join('');
            pager.innerHTML = pages < 2 ? '' :
                `<button type="button" data-p="${page - 1}" ${page === 1 ? 'disabled' : ''}>Trước</button>` +
                Array.from({ length: pages }, (_, i) => `<button type="button" data-p="${i + 1}" class="${i + 1 === page ? 'active' : ''}">${i + 1}</button>`).join('') +
                `<button type="button" data-p="${page + 1}" ${page === pages ? 'disabled' : ''}>Sau</button>`;
        }
        async function reload() {
            message('Đang tải...');
            try {
                items = await load();
                draw();
            } catch (e) {
                message(`<p role="alert">${esc(e.message)}</p><button class="btn btn-outline" type="button" data-retry>Thử lại</button>`);
            }
        }
        pager.onclick = (e) => {
            const b = e.target.closest('[data-p]');
            if (!b || b.disabled) return;
            page = Number(b.dataset.p); setParam(pageKey, page > 1 ? page : ''); draw();
        };
        body.addEventListener('click', (e) => { if (e.target.closest('[data-retry]')) reload(); });
        filters.forEach((f) => {
            const el = control(f);
            if (params().get(f.name) !== null) el.value = params().get(f.name);
            el.addEventListener(el.type === 'search' ? 'input' : 'change', () => {
                setParam(f.name, el.value); setParam(pageKey, ''); page = 1; draw();
            });
        });
        reload();
        return { reload, find: (id) => items.find((x) => String(x.id) === String(id)), all: () => items };
    }

    /* ---------------- Ô nhập ---------------- */
    const field = (name, label, control, hint = '', cls = '') =>
        `<div class="field ${cls}" data-field="${name}"><label for="f-${name}">${label}</label>${control}${hint ? `<small>${hint}</small>` : ''}</div>`;
    const input = (name, label, { type = 'text', value = '', attrs = '', hint = '', cls = '' } = {}) =>
        field(name, label, `<input class="input" id="f-${name}" name="${name}" type="${type}" value="${esc(value)}" ${attrs}>`, hint, cls);
    const options = (items, selected, placeholder) =>
        (placeholder === undefined ? '' : `<option value="">${esc(placeholder)}</option>`) +
        items.map(([v, l]) => `<option value="${esc(v)}" ${String(v) === String(selected ?? '') ? 'selected' : ''}>${esc(l)}</option>`).join('');
    const select = (name, label, items, selected, { placeholder = 'Chọn', attrs = '', hint = '', cls = '' } = {}) =>
        field(name, label, `<select class="select" id="f-${name}" name="${name}" ${attrs}>${options(items, selected, placeholder)}</select>`, hint, cls);
    const filter = (name, label, items) =>
        `<select class="select" name="${name}" aria-label="${label}">${options(items, '', label)}</select>`;
    const search = (name, label) =>
        `<div class="search"><input class="input" type="search" name="${name}" aria-label="${label}" placeholder="${label}"></div>`;

    /* ---------------- Lỗi hiện tại trường hoặc nút ---------------- */
    function clearErrors(root) {
        $$('[data-err]', root).forEach((e) => e.remove());
        $$('.invalid', root).forEach((e) => e.classList.remove('invalid'));
    }
    // Lỗi chung luôn hiện thành dải ở đầu vùng chứa (form, hộp thoại hoặc thẻ), không chèn cạnh nút hay ô nhập làm lệch bố cục.
    function banner(host, message) {
        $$(':scope > .callout[data-err]', host).forEach((e) => e.remove());
        host.insertAdjacentHTML('afterbegin', `<div class="callout danger" data-err role="alert">${esc(message)}</div>`);
        host.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
    }
    function showError(anchor, message) {
        banner(anchor.closest('form,.modal-body,.card') ?? $('#boApp'), message);
    }
    function fieldError(root, name, message) {
        const box = name && $(`[data-field="${CSS.escape(name)}"]`, root);
        if (!box) return false;
        $('.input,.select,.textarea', box)?.classList.add('invalid');
        box.insertAdjacentHTML('beforeend', `<small class="text-danger" data-err role="alert">${esc(message)}</small>`);
        $('input,select,textarea', box)?.focus();
        return true;
    }
    function serverError(root, e, anchor) {
        if (!fieldError(root, e.data?.field, e.message)) banner(root, e.message);
    }
    // Lỗi chung của cả form (không thuộc ô nào) hiện ở đầu form để người dùng thấy ngay, không nằm dưới nút Lưu.
    function topError(form, e) {
        if (!fieldError(form, e.data?.field, e.message)) banner(form, e.message);
    }

    // Kiểm tra theo required / min / max của ô nhập, báo tiếng Việt.
    function validate(form) {
        let ok = true;
        $$('input,select,textarea', form).forEach((el) => {
            const v = el.value.trim(), box = el.closest('[data-field]');
            if (!box || el.disabled) return;
            let msg = '';
            if (el.validity.badInput) msg = 'Giá trị không hợp lệ.';
            else if (el.required && !v) msg = 'Không được để trống.';
            else if (v && el.type === 'number' && el.min !== '' && Number(v) < Number(el.min)) msg = `Phải từ ${num(el.min)} trở lên.`;
            else if (v && el.type === 'number' && el.max !== '' && Number(v) > Number(el.max)) msg = `Không được vượt ${num(el.max)}.`;
            else if (v && el.validity.stepMismatch) msg = 'Số lẻ không hợp lệ.';
            if (msg) { fieldError(form, box.dataset.field, msg); ok = false; }
        });
        return ok;
    }

    /* ---------------- Modal ---------------- */
    function modal(title, body, footer = '') {
        let m = $('#boModal');
        if (!m) { m = document.createElement('div'); m.className = 'modal-backdrop'; m.id = 'boModal'; document.body.appendChild(m); }
        m.innerHTML = `<div class="modal" role="dialog" aria-modal="true" aria-labelledby="boModalTitle">
            <div class="modal-header"><h3 id="boModalTitle">${esc(title)}</h3><button class="btn btn-ghost btn-sm" type="button" data-modal-close>Đóng</button></div>
            <div class="modal-body">${body}</div>${footer}</div>`;
        m.classList.add('open');
        return m;
    }
    // submit(values, form) ném lỗi thì hiện tại chỗ và giữ modal mở.
    function form(title, body, submit, { ok = 'Lưu', danger = false, confirmMessage } = {}) {
        const m = modal(title, `<form novalidate>${body}</form>`,
            `<div class="modal-footer"><div><button class="btn btn-outline" type="button" data-modal-close>Hủy</button>
             <button class="btn ${danger ? 'btn-danger' : 'btn-primary'}" type="button" data-ok>${esc(ok)}</button></div></div>`);
        const f = $('form', m), button = $('[data-ok]', m);
        const run = async () => {
            if (button.disabled) return;
            clearErrors(m);
            if (!validate(f)) return;
            if (confirmMessage && !window.confirm(confirmMessage(Object.fromEntries(new FormData(f))))) return;
            button.disabled = true;
            try {
                await submit(Object.fromEntries([...new FormData(f)].map(([k, v]) => [k, typeof v === 'string' ? v.trim() : v])), f);
                m.classList.remove('open');
            } catch (e) {
                if (!(e.status >= 0)) console.error(e);
                serverError(f, e, button.parentElement);
            }
            button.disabled = false;
        };
        button.onclick = run;
        f.onsubmit = (e) => { e.preventDefault(); run(); };
        return f;
    }
    // Báo trùng ngay khi nhập/chọn: check(values) trả { field, message } hoặc null. Không chiếm focus; bấm Lưu vẫn kiểm lại như cũ.
    function liveCheck(f, names, check) {
        const run = () => {
            $$('[data-live]', f).forEach((e) => { $('.invalid', e.parentElement)?.classList.remove('invalid'); e.remove(); });
            const hit = check(Object.fromEntries(new FormData(f)));
            const box = hit && $(`[data-field="${CSS.escape(hit.field)}"]`, f);
            if (!box) return;
            $('.input,.select,.textarea', box)?.classList.add('invalid');
            box.insertAdjacentHTML('beforeend', `<small class="text-danger" data-err data-live role="alert">${esc(hit.message)}</small>`);
        };
        names.forEach((n) => $$(`[name="${CSS.escape(n)}"]`, f).forEach((el) => el.addEventListener('input', run)));
        run();
    }
    const confirm = (title, message, ok, action) => form(title, `<p>${esc(message)}</p>`, action, { ok, danger: true });

    /* Ủy quyền click theo data-act; lỗi của hành động hiện ngay dưới nút bấm. */
    function on(root, handlers) {
        root.addEventListener('click', async (e) => {
            const b = e.target.closest('[data-act]');
            if (!b || b.disabled || !handlers[b.dataset.act]) return;
            clearErrors(b.closest('tr,.card') || root);
            $$('[data-top-err]', root).forEach((e) => e.remove());
            b.disabled = true;
            try { await handlers[b.dataset.act](b.dataset.id, b); }
            catch (err) {
                if (!(err.status >= 0)) console.error(err);
                // Lỗi của mọi nút hiện thành dải trên đầu trang, không chèn cạnh nút làm vỡ hàng hay ô.
                root.insertAdjacentHTML('afterbegin', `<div class="callout danger" data-top-err role="alert">${esc(err.message)}</div>`);
                root.scrollIntoView({ block: 'start' });
            }
            b.disabled = false;
        });
    }
    const button = (act, label, id = '', kind = 'outline') =>
        `<button class="btn btn-${kind} btn-sm" type="button" data-act="${act}" data-id="${esc(id)}">${label}</button>`;

    return {
        get, send, upload, num, kg, date, today, badge, params, setParam, view, clear, list, field, input, select, options,
        filter, search, clearErrors, showError, fieldError, serverError, topError, validate, modal, form, liveCheck, confirm, on, button,
        app: $('#boApp'), actions: $('#boActions'), owner: document.body.dataset.page.startsWith('owner-')
    };
})();
