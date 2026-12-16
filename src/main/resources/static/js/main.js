// Gửi JSON kèm CSRF token (Spring Security chặn POST/PUT/DELETE thiếu token).
async function postJson(url, body, method = 'POST') {
    const token = document.querySelector('meta[name="_csrf"]')?.content;
    const header = document.querySelector('meta[name="_csrf_header"]')?.content;
    const headers = { 'Content-Type': 'application/json' };
    if (token && header) headers[header] = token;

    const res = await fetch(url, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    if (res.redirected) throw new Error('Phiên đăng nhập đã thay đổi. Vui lòng đăng nhập lại.');
    const data = res.headers.get('Content-Type')?.includes('application/json') ? await res.json() : null;
    if (!res.ok) throw Object.assign(new Error(data?.message || res.statusText), { status: res.status, data });
    return data;
}

// Giỏ và thanh toán lấy lại giá từ máy chủ khi ưu đãi gần nhất kết thúc.
let priceRefreshTimer;
function schedulePriceRefresh(items, refresh) {
    clearTimeout(priceRefreshTimer);
    const ends = items.map((line) => Date.parse(line.ket_thuc_khuyen_mai)).filter(Number.isFinite);
    if (!ends.length) return;
    const end = Math.min(...ends);
    function check() {
        const remaining = end - Date.now();
        if (remaining > 0) priceRefreshTimer = setTimeout(check, Math.min(remaining, 2147483647));
        else refresh();
    }
    priceRefreshTimer = setTimeout(check, Math.max(1000, Math.min(end - Date.now(), 2147483647)));
}
