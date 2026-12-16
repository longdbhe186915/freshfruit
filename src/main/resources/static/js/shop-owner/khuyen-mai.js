'use strict';

// GET /shop-owner/khuyen-mai. Mỗi quy cách có một lịch riêng và giữ nguyên giá gốc.
(() => {
    const spec = (v) => `${BO.num(v.so_luong)} ${v.don_vi}`;
    const times = (value) => esc(BO.date(value) + ' ' + value.slice(11, 16));
    const states = {
        active: ['Đang giảm', 'success'],
        scheduled: ['Sắp diễn ra', 'info'],
        ended: ['Đã hết hạn', 'warning'],
        none: ['Chưa đặt', '']
    };

    function state(sale) {
        if (!sale) return 'none';
        const now = Date.now();
        if (now >= Date.parse(sale.ket_thuc + '+07:00')) return 'ended';
        return now >= Date.parse(sale.bat_dau + '+07:00') ? 'active' : 'scheduled';
    }

    async function load() {
        const [products, rows] = await Promise.all([BO.get('/api/quan-tri/san-pham'), BO.get('/api/quan-tri/bien-the')]);
        const grouped = Map.groupBy(rows, (v) => v.san_pham_id);
        return products.flatMap((p) => (grouped.get(p.id) || [null]).map((v) => ({
            ...v, ten_san_pham: p.ten, anh: p.anh_dai_dien
        }))).sort((a, b) => {
            if (a.sap_het_han && b.sap_het_han) return a.han_gan_nhat.localeCompare(b.han_gan_nhat);
            return Number(!!b.sap_het_han) - Number(!!a.sap_het_han);
        });
    }

    function expiry(v) {
        if (!v.han_gan_nhat) return 'Chưa có hàng đủ điều kiện';
        return esc(BO.date(v.han_gan_nhat)) + (v.sap_het_han ? '<br>' + BO.badge('Sắp hết hạn', 'warning') : '');
    }

    function row(v) {
        const sale = v.khuyen_mai;
        const image = v.anh ? `<img class="thumb-sm" src="${esc(v.anh)}" alt="" loading="lazy">` : '';
        const price = sale && v.gia != null ? Math.max(0, v.gia - sale.so_tien_giam) : null;
        const edit = v.gia > 0 ? BO.button('promotion', sale ? 'Sửa lịch' : 'Đặt giảm giá', v.id)
            : `<a href="/shop-owner/bien-the">${v.id ? 'Đặt giá gốc' : 'Thêm quy cách'}</a>`;
        return `<tr>
            <td><div class="row">${image}<div><strong>${esc(v.ten_san_pham)}</strong>
                <div class="muted small">${esc(v.sku || '')}</div></div></div></td>
            <td>${v.id ? esc(spec(v)) : 'Chưa có'}</td>
            <td>${expiry(v)}</td>
            <td>${v.gia == null ? '—' : money(v.gia)}</td>
            <td>${price == null ? '—' : `<strong>${money(price)}</strong><div class="muted small">Giảm ${money(v.gia - price)}</div>`}</td>
            <td>${sale ? `${times(sale.bat_dau)}<br>đến ${times(sale.ket_thuc)}` : '—'}</td>
            <td>${BO.badge(...states[state(sale)])}</td>
            <td><div class="cell-actions">${edit}${sale ? BO.button('removeSale', 'Gỡ', v.id) : ''}</div></td>
        </tr>`;
    }

    const variants = BO.list(BO.app, {
        heads: ['Sản phẩm', 'Quy cách', 'Hạn dùng gần nhất', 'Giá gốc', 'Giá khuyến mãi', 'Thời gian', 'Trạng thái', 'Thao tác'],
        load, row, empty: 'Không tìm thấy sản phẩm phù hợp.',
        filters: [
            { name: 'q', html: BO.search('q', 'Tìm sản phẩm hoặc SKU'),
                test: (v, q) => khopTuKhoa(v.ten_san_pham, q) || khopTuKhoa(v.sku, q) },
            { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái', Object.entries(states).map(([k, [label]]) => [k, label])),
                test: (v, value) => state(v.khuyen_mai) === value },
            { name: 'han_dung', html: BO.filter('han_dung', 'Mọi hạn dùng', [['gan', 'Sắp hết hạn']]),
                test: (v) => v.sap_het_han }
        ]
    });

    async function loadCampaigns(form, current) {
        const select = $('[name="chien_dich_id"]', form);
        const retry = $('[data-retry-campaigns]', form);
        retry.hidden = true;
        try {
            const campaigns = await BO.get('/api/quan-tri/chien-dich');
            const options = campaigns.flatMap((c) => {
                const ended = c.trang_thai === 'ended' || Date.parse(c.ket_thuc + '+07:00') <= Date.now();
                if (ended && c.id !== current) return [];
                const label = c.ten + ' · ' + BO.date(c.bat_dau) + ' ' + c.bat_dau.slice(11, 16)
                    + ' đến ' + BO.date(c.ket_thuc) + ' ' + c.ket_thuc.slice(11, 16);
                return [[c.id, label + (ended ? ' (đã kết thúc)' : '')]];
            });
            if (current && !options.some(([id]) => id === current)) options.push([current, 'Sự kiện đã lưu #' + current]);
            select.innerHTML = BO.options(options, current, 'Không chọn sự kiện');
            select.disabled = false;
            $('[data-no-campaigns]', form).hidden = options.length > 0;
        } catch {
            retry.hidden = false;
        }
    }

    function promotion(v) {
        const schedule = v.khuyen_mai;
        const form = BO.form(`Khuyến mãi · ${v.ten_san_pham} (${spec(v)})`,
            `<p>Giá gốc <strong>${money(v.gia)}</strong></p>
             <p>Hạn dùng gần nhất · ${expiry(v)}</p>
             <p class="muted small">Giá giảm áp dụng cho cả quy cách, bao gồm các lô còn hạn dài hơn.</p>
             <div class="form-grid">
                ${BO.input('so_tien_giam', 'Số tiền giảm (đ)', { type: 'number', cls: 'full',
                    value: schedule?.so_tien_giam ?? '', attrs: `required min="1" max="${Number(v.gia)}" step="1"` })}
                ${BO.input('bat_dau', 'Bắt đầu', { type: 'datetime-local', value: schedule?.bat_dau ?? '', attrs: 'required' })}
                ${BO.input('ket_thuc', 'Kết thúc', { type: 'datetime-local', value: schedule?.ket_thuc ?? '', attrs: 'required' })}
                ${BO.select('chien_dich_id', 'Sự kiện (không bắt buộc)', [], null, {
                    cls: 'full', attrs: 'disabled', placeholder: schedule?.chien_dich_id ? 'Giữ sự kiện đã lưu' : 'Không chọn sự kiện',
                    hint: 'Sự kiện chỉ dùng để phân loại. Số tiền và thời gian giảm theo lịch trên.'
                })}
             </div>
             <p class="muted small" data-no-campaigns hidden>Chưa có sự kiện. Bạn có thể tạo tại <a href="/shop-owner/chien-dich" target="_blank" rel="noopener">Chiến dịch</a>.</p>
             <button class="btn btn-outline btn-sm" type="button" data-retry-campaigns hidden>Không tải được sự kiện. Thử lại</button>
             <p class="muted small mt-8">Giờ Việt Nam. Mỗi quy cách có một lịch giảm giá.</p>
             <p class="mt-16" data-sale-preview aria-live="polite"></p>`,
            async (values) => {
                await BO.send(`/api/quan-tri/bien-the/${v.id}/khuyen-mai`, {
                    so_tien_giam: Number(values.so_tien_giam), bat_dau: values.bat_dau, ket_thuc: values.ket_thuc,
                    ...(values.chien_dich_id !== undefined && { chien_dich_id: values.chien_dich_id ? Number(values.chien_dich_id) : null })
                }, 'PUT');
                toast('Đã lưu giá khuyến mãi.');
                variants.reload();
            }, { ok: schedule ? 'Cập nhật lịch' : 'Lưu khuyến mãi' });
        const refreshCampaigns = () => loadCampaigns(form, schedule?.chien_dich_id);
        $('[data-retry-campaigns]', form).onclick = refreshCampaigns;
        refreshCampaigns();
        const amount = $('[name="so_tien_giam"]', form);
        function preview() {
            const discount = Number(amount.value);
            $('[data-sale-preview]', form).textContent = discount > 0 && discount <= v.gia && Number.isInteger(discount)
                ? 'Giá khuyến mãi ' + money(v.gia - discount) : '';
        }
        amount.addEventListener('input', preview);
        preview();
    }

    BO.on(BO.app, {
        promotion: (id) => promotion(variants.find(id)),
        removeSale: (id) => {
            const v = variants.find(id);
            BO.confirm('Gỡ khuyến mãi', `Gỡ lịch giảm giá của ${v.ten_san_pham} (${spec(v)})?`, 'Gỡ', async () => {
                await BO.send(`/api/quan-tri/bien-the/${id}/khuyen-mai`, undefined, 'DELETE');
                toast('Đã gỡ khuyến mãi.');
                variants.reload();
            });
        }
    });
})();
