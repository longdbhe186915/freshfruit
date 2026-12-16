'use strict';
(() => {
    const state = {
        preset: '30',
        data: null,
        productQuery: '',
        traceType: '',
        traceQuery: '',
        traceItemKey: ''
    };

    const EVENT_LABELS = {
        BAN_HANG: { label: 'Bán hàng', badge: 'success' },
        HOAN_TIEN: { label: 'Hoàn tiền', badge: 'warning' },
        TON_THAT_HOAN_KHO: { label: 'Tổn thất hoàn', badge: 'danger' },
        TON_THAT_KHO: { label: 'Tổn thất kho', badge: 'danger' },
        NHAP_HOAN_DAT: { label: 'Nhập hoàn đạt', badge: 'info' },
        CHO_HOAN: { label: 'Chờ hoàn', badge: 'warning' },
        HOAN_TIEN_CHUA_GIAO: { label: 'Hoàn chưa giao', badge: 'info' }
    };

    const ITEM_TYPE_LABELS = {
        sku: 'SKU',
        combo: 'Combo',
        hao_hut_tho: 'Hao hụt hàng thô',
        chua_phan_bo: 'Chưa phân bổ'
    };

    function vnTodayIso(now = new Date()) {
        return new Intl.DateTimeFormat('en-CA', {
            timeZone: 'Asia/Ho_Chi_Minh',
            year: 'numeric',
            month: '2-digit',
            day: '2-digit'
        }).format(now);
    }

    function shiftIsoDate(isoDate, deltaDays) {
        const [y, m, d] = isoDate.split('-').map(Number);
        const utc = new Date(Date.UTC(y, m - 1, d + deltaDays));
        return utc.toISOString().slice(0, 10);
    }

    function computePresetRange(preset, now = new Date()) {
        const to = vnTodayIso(now);
        if (preset === 'today') return { from: to, to };
        if (preset === '7') return { from: shiftIsoDate(to, -6), to };
        return { from: shiftIsoDate(to, -29), to };
    }

    function vnd(n) {
        const val = Number(n ?? 0);
        if (!Number.isFinite(val)) return '0 đ';
        return new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 }).format(val) + ' đ';
    }

    function fmtIsoDate(iso) {
        if (!iso || typeof iso !== 'string') return '—';
        const parts = iso.slice(0, 10).split('-');
        return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : iso;
    }

    function fmtDateTimeVn(iso) {
        if (!iso) return '—';
        try {
            return new Date(iso).toLocaleString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' });
        } catch {
            return String(iso);
        }
    }

    function sumBy(rows, key) {
        return rows.reduce((sum, r) => sum + Number(r[key] ?? 0), 0);
    }

    async function fetchReport(from, to) {
        const params = new URLSearchParams();
        if (from) params.set('tu', from);
        if (to) params.set('den', to);
        const res = await fetch(`/api/quan-tri/doanh-thu?${params.toString()}`, {
            headers: { Accept: 'application/json' }
        });
        if (res.redirected) throw new Error('Phiên đăng nhập đã thay đổi. Vui lòng đăng nhập lại bằng tài khoản Chủ shop.');
        const isJson = res.headers.get('Content-Type')?.includes('application/json');
        const payload = isJson ? await res.json() : null;
        if (!res.ok) throw new Error(payload?.message || 'Không tải được báo cáo doanh thu.');
        return payload;
    }

    function syncPresetButtons() {
        document.querySelectorAll('[data-range-preset]').forEach((btn) => {
            btn.classList.toggle('active', btn.dataset.rangePreset === state.preset);
        });
    }

    function renderWarnings(data) {
        const el = $('#reportWarnings');
        if (!el) return;
        const blocks = [];
        const cb = data.canh_bao || {};

        if ((cb.gia_von_da_doi_soat || []).length) {
            const rows = cb.gia_von_da_doi_soat.map((r) =>
                `<li>${esc(r.ma_phieu)} · ${esc(r.sku)} · Lô ${esc(r.ma_lo)}: giá gốc ${esc(vnd(r.gia_von_goc))}; giá đối soát ${esc(vnd(r.gia_von_doi_soat))}/gói.</li>`
            ).join('');
            blocks.push(`<details class="notice notice-info">
                <summary>Đã đối soát giá vốn ${cb.gia_von_da_doi_soat.length} dòng chứng từ theo phiếu đóng gói gốc</summary>
                <p class="small mt-8">Các tổng bên dưới dùng giá vốn đã đối soát lỗi gram/kg. Chứng từ gốc được giữ nguyên.</p>
                <ul class="report-warning-list">${rows}</ul>
            </details>`);
        }

        if (cb.co_canh_bao_gia_von) {
            const list = (cb.thieu_gia_von || []).slice(0, 10).map((w) =>
                `<li><strong>${esc(w.sku || w.ma_don || '')}</strong>: ${esc(w.chi_tiet)}</li>`
            ).join('');
            const more = (cb.thieu_gia_von || []).length > 10
                ? `<li>Còn ${cb.thieu_gia_von.length - 10} dòng cảnh báo khác ở bảng truy vết.</li>`
                : '';
            blocks.push(`
                <div class="notice notice-warning" role="alert">
                    <strong>${esc(cb.thieu_gia_von_thong_bao || 'Chưa đủ dữ liệu giá vốn')}</strong>
                    <div class="small mt-8">Phát hiện ${(cb.thieu_gia_von || []).length} chứng từ chưa đủ căn cứ xác định giá vốn. Các khoản này cần được đối soát trước khi chốt lãi/lỗ.</div>
                    ${list ? `<ul class="report-warning-list">${list}${more}</ul>` : ''}
                </div>`);
        }

        if (cb.hoan_khac_ky && cb.hoan_khac_ky_thong_bao) {
            blocks.push(`<div class="notice notice-info mt-16">${esc(cb.hoan_khac_ky_thong_bao)}</div>`);
        }

        const extraNotes = [];
        if ((cb.khieu_nai_cu_chua_co_phieu_hoan || []).length) {
            const items = cb.khieu_nai_cu_chua_co_phieu_hoan
                .map((c) => `#${esc(c.khieu_nai_id)} (${esc(c.ma_don)}, ${esc(c.trang_thai)}, ${vnd(c.so_tien)})`)
                .join('; ');
            extraNotes.push(`Khiếu nại từ dữ liệu demo cũ chưa có phiếu hoàn tiền đối ứng, chưa tính vào tiền thực hoàn: ${items}.`);
        }
        if ((cb.lo_khoa_het_han_cho_huy || []).length) {
            extraNotes.push(`Có ${cb.lo_khoa_het_han_cho_huy.length} lô/SKU đang khóa hoặc quá hạn còn tồn chưa lập phiếu hủy kho (chưa tính vào tổn thất để tránh cộng trùng khi hủy).`);
        }
        if (extraNotes.length) {
            blocks.push(`<details class="notice notice-info mt-16 small"><summary>Dữ liệu cần đối soát thêm</summary>${extraNotes.map((n) => `<p>${esc(n)}</p>`).join('')}</details>`);
        }

        el.innerHTML = blocks.join('');
    }

    function renderStats(data) {
        const t = data.tong;
        const dt = data.dong_tien;
        const profitClass = Number(t.lai_lo_gop ?? 0) >= 0 ? 'text-success' : 'text-danger';
        const expectedNote = Number(dt.cho_hoan_don_da_giao ?? 0) > 0
            ? `Dự kiến sau chờ hoàn: <strong>${esc(vnd(t.lai_du_kien_sau_hoan))}</strong> · `
            : '';

        $('#reportStats').innerHTML = `
            <div class="card stat-card">
                <div>
                    <div class="value">${esc(vnd(t.doanh_thu_thuan))}</div>
                    <div class="label">Doanh thu thuần</div>
                    <div class="report-stat-sub">Bán hàng ${esc(vnd(t.doanh_thu_hang))} − Hoàn hàng ${esc(vnd(t.hoan_tien_hang))} (${num(t.so_don_giao_thanh_cong)} đơn giao)</div>
                </div>
            </div>
            <div class="card stat-card">
                <div>
                    <div class="value">${esc(vnd(t.gia_von))}</div>
                    <div class="label">Giá vốn hàng bán</div>
                    <div class="report-stat-sub">Theo đúng lô trên phiếu xuất kho · Đang giao: ${esc(vnd(t.hang_dang_giao_gia_tri))}</div>
                </div>
            </div>
            <div class="card stat-card">
                <div>
                    <div class="value">${esc(vnd(t.ton_that_hang))}</div>
                    <div class="label">Tổn thất hàng</div>
                    <div class="report-stat-sub">Hoàn kho hỏng/thiếu ${esc(vnd(t.ton_that_hoan))} · Hủy/hao hụt kho ${esc(vnd(t.ton_that_kho))}</div>
                </div>
            </div>
            <div class="card stat-card">
                <div>
                    <div class="value ${profitClass}">${esc(vnd(t.lai_lo_gop))}</div>
                    <div class="label">Lãi/lỗ gộp sau tổn thất</div>
                    <div class="report-stat-sub">${expectedNote}${esc(t.ghi_chu_chi_phi)}</div>
                </div>
            </div>`;
    }

    function renderCashflowAndShipping(data) {
        const dt = data.dong_tien;
        const vc = data.van_chuyen;
        const t = data.tong;

        $('#reportCashflow').innerHTML = `
            <div class="summary-row">
                <div>
                    <strong>Tiền thực thu trong kỳ</strong>
                    <div class="small muted">COD: ${esc(vnd(dt.tien_thuc_thu_cod))} · Online: ${esc(vnd(dt.tien_thuc_thu_online))}</div>
                </div>
                <strong>${esc(vnd(dt.tien_thuc_thu))}</strong>
            </div>
            <div class="summary-row">
                <div>
                    <strong>Tiền thực hoàn trong kỳ</strong>
                    <div class="small muted">Đơn chưa giao: ${esc(vnd(dt.tien_thuc_hoan_don_chua_giao))}</div>
                </div>
                <strong>${esc(vnd(dt.tien_thuc_hoan))}</strong>
            </div>
            <div class="summary-row">
                <div>
                    <strong>Chờ hoàn (${num(dt.cho_hoan_so_phieu)} phiếu)</strong>
                    <div class="small muted">Đơn đã giao: ${esc(vnd(dt.cho_hoan_don_da_giao))} · Đơn chưa giao: ${esc(vnd(dt.cho_hoan_don_chua_giao))}</div>
                </div>
                <strong>${esc(vnd(dt.cho_hoan))}</strong>
            </div>
            <div class="summary-row total">
                <div>
                    <span>Khách trả trước chưa giao (${num(dt.khach_tra_truoc_so_don)} đơn)</span>
                    <div class="small muted">Chưa ghi nhận vào doanh thu bán hàng</div>
                </div>
                <span>${esc(vnd(dt.khach_tra_truoc_chua_giao))}</span>
            </div>`;

        $('#reportShipping').innerHTML = `
            <div class="summary-row">
                <span>Phí ship thu trên đơn đã giao</span>
                <strong>${esc(vnd(vc.phi_ship_thu_don_giao))}</strong>
            </div>
            <div class="summary-row">
                <span>Phí ship thực thu (cùng dòng tiền)</span>
                <strong>${esc(vnd(vc.phi_ship_thuc_thu))}</strong>
            </div>
            <div class="summary-row">
                <span>Phí ship hoàn lại khách</span>
                <strong>${esc(vnd(vc.phi_ship_hoan))}</strong>
            </div>
            <div class="summary-row">
                <span>Chênh lệch thu − hoàn phí ship</span>
                <strong>${esc(vnd(vc.phi_ship_rong))}</strong>
            </div>
            <div class="summary-row">
                <span>Hàng đạt nhập hoàn về kho (return_in)</span>
                <strong>${esc(vnd(t.hang_nhan_hoan_dat_gia_tri))}</strong>
            </div>
            <div class="summary-row">
                <span>Hàng xuất kho đang giao / chờ hoàn kho (${num(t.hang_dang_giao_so_van_don)} vận đơn)</span>
                <strong>${esc(vnd(t.hang_dang_giao_gia_tri))}</strong>
            </div>`;

        $('#reportShippingNote').textContent = vc.ghi_chu || '';
    }

    function renderDailyTable(data) {
        const rows = data.theo_ngay || [];
        const label = $('#dailyRangeLabel');
        if (label) label.textContent = `${fmtIsoDate(data.bo_loc.tu_ngay)} – ${fmtIsoDate(data.bo_loc.den_ngay)}`;
        const wrap = $('#reportDailyWrap');
        if (!rows.length) {
            wrap.innerHTML = '<div class="empty-state">Chưa có giao dịch bán hàng, hoàn tiền hoặc tổn thất kho trong khoảng ngày này.</div>';
            return;
        }
        const t = data.tong;
        wrap.innerHTML = `
            <div class="table-wrap">
                <table class="data-table">
                    <thead>
                        <tr>
                            <th>Ngày (VN)</th>
                            <th class="num-col">Đơn giao</th>
                            <th class="num-col">Doanh thu sau giảm</th>
                            <th class="num-col">Hoàn tiền hàng</th>
                            <th class="num-col">Doanh thu thuần</th>
                            <th class="num-col">Giá vốn</th>
                            <th class="num-col">Tổn thất</th>
                            <th class="num-col">Lãi/lỗ gộp</th>
                        </tr>
                    </thead>
                    <tbody>
                        ${rows.map((r) => {
                            const cls = Number(r.lai_lo_gop ?? 0) >= 0 ? 'text-success' : 'text-danger';
                            return `<tr>
                                <td class="nowrap">${esc(fmtIsoDate(r.ngay))}</td>
                                <td class="num-col">${num(r.so_don)}</td>
                                <td class="num-col">${esc(vnd(r.doanh_thu_hang))}</td>
                                <td class="num-col">${esc(vnd(r.hoan_tien_hang))}</td>
                                <td class="num-col"><strong>${esc(vnd(r.doanh_thu_thuan))}</strong></td>
                                <td class="num-col">${esc(vnd(r.gia_von))}</td>
                                <td class="num-col">${esc(vnd(r.ton_that))}</td>
                                <td class="num-col ${cls}"><strong>${esc(vnd(r.lai_lo_gop))}</strong></td>
                            </tr>`;
                        }).join('')}
                        <tr class="row-total">
                            <td>Tổng cộng</td>
                            <td class="num-col">${num(t.so_don_giao_thanh_cong)}</td>
                            <td class="num-col">${esc(vnd(t.doanh_thu_hang))}</td>
                            <td class="num-col">${esc(vnd(t.hoan_tien_hang))}</td>
                            <td class="num-col">${esc(vnd(t.doanh_thu_thuan))}</td>
                            <td class="num-col">${esc(vnd(t.gia_von))}</td>
                            <td class="num-col">${esc(vnd(t.ton_that_hang))}</td>
                            <td class="num-col">${esc(vnd(t.lai_lo_gop))}</td>
                        </tr>
                    </tbody>
                </table>
            </div>`;
    }

    function renderProductTable(data) {
        const allRows = data.theo_san_pham || [];
        const q = state.productQuery.trim();
        const rows = allRows.filter((r) => khopTuKhoa(`${r.ten_hang} ${r.sku} ${ITEM_TYPE_LABELS[r.loai_hang] || ''}`, q));
        const wrap = $('#reportProductWrap');
        if (!allRows.length) {
            wrap.innerHTML = '<div class="empty-state">Chưa có dữ liệu sản phẩm / SKU / combo trong khoảng ngày này.</div>';
            return;
        }
        if (!rows.length) {
            wrap.innerHTML = '<div class="empty-state">Không tìm thấy mặt hàng phù hợp với từ khóa.</div>';
            return;
        }
        const sumRev = sumBy(rows, 'doanh_thu_hang');
        const sumRef = sumBy(rows, 'hoan_tien_hang');
        const sumNet = sumBy(rows, 'doanh_thu_thuan');
        const sumCogs = sumBy(rows, 'gia_von');
        const sumLoss = sumBy(rows, 'ton_that');
        const sumProfit = sumBy(rows, 'lai_lo_gop');
        const sumQty = sumBy(rows, 'so_luong_ban');

        wrap.innerHTML = `
            <div class="table-wrap">
                <table class="data-table">
                    <thead>
                        <tr>
                            <th>Mặt hàng / SKU</th>
                            <th>Loại</th>
                            <th class="num-col">SL bán</th>
                            <th class="num-col">Doanh thu sau giảm</th>
                            <th class="num-col">Hoàn tiền hàng</th>
                            <th class="num-col">Doanh thu thuần</th>
                            <th class="num-col">Giá vốn</th>
                            <th class="num-col">Tổn thất</th>
                            <th class="num-col">Lãi/lỗ gộp</th>
                            <th>Truy vết</th>
                        </tr>
                    </thead>
                    <tbody>
                        ${rows.map((r) => {
                            const cls = Number(r.lai_lo_gop ?? 0) >= 0 ? 'text-success' : 'text-danger';
                            const warn = r.canh_bao_gia_von
                                ? '<div><span class="badge badge-warning">Chưa đủ dữ liệu giá vốn</span></div>'
                                : '';
                            return `<tr>
                                <td>
                                    <strong>${esc(r.ten_hang)}</strong>
                                    <div class="small muted">${esc(r.sku)}</div>
                                    ${warn}
                                </td>
                                <td class="nowrap"><span class="badge badge-info">${esc(ITEM_TYPE_LABELS[r.loai_hang] || r.loai_hang)}</span></td>
                                <td class="num-col">${num(r.so_luong_ban)}</td>
                                <td class="num-col">${esc(vnd(r.doanh_thu_hang))}</td>
                                <td class="num-col">${esc(vnd(r.hoan_tien_hang))}</td>
                                <td class="num-col"><strong>${esc(vnd(r.doanh_thu_thuan))}</strong></td>
                                <td class="num-col">${esc(vnd(r.gia_von))}</td>
                                <td class="num-col">${esc(vnd(r.ton_that))}</td>
                                <td class="num-col ${cls}"><strong>${esc(vnd(r.lai_lo_gop))}</strong></td>
                                <td class="nowrap"><button class="btn btn-outline btn-sm" type="button" data-trace-key="${esc(r.key)}" data-trace-label="${esc(r.ten_hang)}">Xem chứng từ</button></td>
                            </tr>`;
                        }).join('')}
                        <tr class="row-total">
                            <td>${q ? 'Tổng nhóm đang lọc' : 'Tổng cộng'}</td>
                            <td></td>
                            <td class="num-col">${num(sumQty)}</td>
                            <td class="num-col">${esc(vnd(sumRev))}</td>
                            <td class="num-col">${esc(vnd(sumRef))}</td>
                            <td class="num-col">${esc(vnd(sumNet))}</td>
                            <td class="num-col">${esc(vnd(sumCogs))}</td>
                            <td class="num-col">${esc(vnd(sumLoss))}</td>
                            <td class="num-col">${esc(vnd(sumProfit))}</td>
                            <td></td>
                        </tr>
                    </tbody>
                </table>
            </div>`;
    }

    function renderTraceTable(data) {
        const badge = $('#traceItemBadge');
        const clearBtn = $('#traceItemClear');
        if (badge && clearBtn) {
            if (state.traceItemKey) {
                badge.hidden = false;
                clearBtn.hidden = false;
            } else {
                badge.hidden = true;
                clearBtn.hidden = true;
                badge.textContent = '';
            }
        }

        const all = data.truy_vet || [];
        const filtered = all.filter((r) => {
            if (state.traceItemKey && r.key !== state.traceItemKey) return false;
            if (state.traceType && r.loai_su_kien !== state.traceType) return false;
            return khopTuKhoa(`${r.ma_don} ${r.ten_hang} ${r.ma_lo} ${r.ma_phieu_kho} ${r.ma_giao_dich_hoan} ${r.ghi_chu}`, state.traceQuery);
        });

        const wrap = $('#reportTraceWrap');
        if (!all.length) {
            wrap.innerHTML = '<div class="empty-state">Chưa có chứng từ phát sinh trong kỳ.</div>';
            return;
        }
        if (!filtered.length) {
            wrap.innerHTML = '<div class="empty-state">Không có chứng từ phù hợp với bộ lọc hiện tại.</div>';
            return;
        }

        wrap.innerHTML = `
            <div class="table-wrap">
                <table class="data-table">
                    <thead>
                        <tr>
                            <th>Thời điểm (VN)</th>
                            <th>Sự kiện</th>
                            <th>Mặt hàng</th>
                            <th>Đơn hàng</th>
                            <th>Lô / Phiếu kho</th>
                            <th>Phiếu hoàn</th>
                            <th class="num-col">Doanh thu</th>
                            <th class="num-col">Hoàn tiền</th>
                            <th class="num-col">Giá vốn</th>
                            <th class="num-col">Tổn thất</th>
                            <th class="num-col">Lãi/lỗ</th>
                            <th>Ghi chú</th>
                        </tr>
                    </thead>
                    <tbody>
                        ${filtered.map((r) => {
                            const meta = EVENT_LABELS[r.loai_su_kien] || { label: r.loai_su_kien, badge: 'info' };
                            const cls = Number(r.lai_lo_gop ?? 0) >= 0 ? 'text-success' : 'text-danger';
                            const orderHtml = r.don_id
                                ? `<a class="link-more" href="/shop-owner/don-hang">${esc(r.ma_don)}</a>`
                                : esc(r.ma_don || '—');
                            const lotText = r.ma_lo && r.ma_lo !== '—'
                                ? `<a class="link-more" href="/shop-owner/lo">${esc(r.ma_lo)}</a>`
                                : '—';
                            const docText = r.ma_phieu_kho && r.ma_phieu_kho !== '—'
                                ? `<a class="link-more" href="/shop-owner/phieu-kho">${esc(r.ma_phieu_kho)}</a>`
                                : '—';
                            const refundText = r.phieu_hoan_id
                                ? `<a class="link-more" href="/shop-owner/hoan-tien">#${num(r.phieu_hoan_id)} · ${esc(r.ma_giao_dich_hoan || '')}</a>`
                                : '—';
                            const warnBadge = r.canh_bao_gia_von
                                ? '<div><span class="badge badge-warning">Nghi thiếu/sai giá vốn</span></div>'
                                : '';
                            return `<tr>
                                <td class="nowrap small">${esc(fmtDateTimeVn(r.thoi_diem))}</td>
                                <td class="nowrap"><span class="badge badge-${meta.badge}">${esc(meta.label)}</span></td>
                                <td><strong>${esc(r.ten_hang)}</strong>${warnBadge}</td>
                                <td class="nowrap">${orderHtml}</td>
                                <td class="small">${lotText}<div class="muted">${docText}</div></td>
                                <td class="small nowrap">${refundText}</td>
                                <td class="num-col">${esc(vnd(r.doanh_thu_hang))}</td>
                                <td class="num-col">${esc(vnd(r.hoan_tien_hang))}</td>
                                <td class="num-col">${esc(vnd(r.gia_von))}</td>
                                <td class="num-col">${esc(vnd(r.ton_that))}</td>
                                <td class="num-col ${cls}"><strong>${esc(vnd(r.lai_lo_gop))}</strong></td>
                                <td class="small">${esc(r.ghi_chu || '—')}</td>
                            </tr>`;
                        }).join('')}
                    </tbody>
                </table>
            </div>`;
    }

    function renderAll(data) {
        state.data = data;
        $('#reportFrom').value = data.bo_loc.tu_ngay;
        $('#reportTo').value = data.bo_loc.den_ngay;
        renderWarnings(data);
        renderStats(data);
        renderCashflowAndShipping(data);
        renderDailyTable(data);
        renderProductTable(data);
        renderTraceTable(data);
    }

    async function load(from, to) {
        const statusEl = $('#reportStatus');
        const bodyEl = $('#reportBody');
        const warningsEl = $('#reportWarnings');
        statusEl.innerHTML = '<div class="card empty-state" role="status">Đang tải báo cáo doanh thu và lãi/lỗ gộp...</div>';
        bodyEl.hidden = true;
        if (warningsEl) warningsEl.innerHTML = '';

        try {
            const data = await fetchReport(from, to);
            statusEl.innerHTML = '';
            bodyEl.hidden = false;
            renderAll(data);
        } catch (err) {
            bodyEl.hidden = true;
            statusEl.innerHTML = `
                <div class="card empty-state">
                    <p class="text-danger" role="alert">${esc(err.message)}</p>
                    <button class="btn btn-outline mt-16" type="button" data-report-retry>Thử lại</button>
                </div>`;
        }
    }

    function init() {
        if (!$('#reportFilterForm')) return;
        const initial = computePresetRange('30');
        $('#reportFrom').value = initial.from;
        $('#reportTo').value = initial.to;
        syncPresetButtons();

        document.querySelectorAll('[data-range-preset]').forEach((btn) => {
            btn.addEventListener('click', () => {
                state.preset = btn.dataset.rangePreset;
                syncPresetButtons();
                const range = computePresetRange(state.preset);
                $('#reportFrom').value = range.from;
                $('#reportTo').value = range.to;
                load(range.from, range.to);
            });
        });

        $('#reportFilterForm').addEventListener('submit', (e) => {
            e.preventDefault();
            const from = $('#reportFrom').value;
            const to = $('#reportTo').value;
            if (!from || !to) return toast('Chọn đầy đủ Từ ngày và Đến ngày.', 'error');
            if (from > to) return toast('Từ ngày không được sau đến ngày.', 'error');
            state.preset = '';
            syncPresetButtons();
            load(from, to);
        });

        $('#reportReload').addEventListener('click', () => {
            load($('#reportFrom').value, $('#reportTo').value);
        });

        $('#productSearch').addEventListener('input', (e) => {
            state.productQuery = e.target.value;
            if (state.data) renderProductTable(state.data);
        });

        $('#traceType').addEventListener('change', (e) => {
            state.traceType = e.target.value;
            if (state.data) renderTraceTable(state.data);
        });

        $('#traceSearch').addEventListener('input', (e) => {
            state.traceQuery = e.target.value;
            if (state.data) renderTraceTable(state.data);
        });

        $('#traceItemClear').addEventListener('click', () => {
            state.traceItemKey = '';
            if (state.data) renderTraceTable(state.data);
        });

        document.addEventListener('click', (e) => {
            if (e.target.closest('[data-report-retry]')) {
                load($('#reportFrom').value, $('#reportTo').value);
                return;
            }
            const traceBtn = e.target.closest('[data-trace-key]');
            if (traceBtn) {
                state.traceItemKey = traceBtn.dataset.traceKey || '';
                const badge = $('#traceItemBadge');
                if (badge) badge.textContent = `Đang lọc: ${traceBtn.dataset.traceLabel || state.traceItemKey}`;
                if (state.data) renderTraceTable(state.data);
                $('#traceSection')?.scrollIntoView({ behavior: 'smooth' });
            }
        });

        load(initial.from, initial.to);
    }

    document.addEventListener('DOMContentLoaded', init);

    if (typeof globalThis !== 'undefined') {
        globalThis.__doanhThuReportTestHooks = { computePresetRange, vnTodayIso, vnd, fmtIsoDate };
    }
})();
