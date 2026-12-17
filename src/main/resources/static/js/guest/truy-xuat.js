'use strict';
(() => {
    const viewer = document.querySelector('#photoView');
    const groups = [];
    for (const item of document.querySelectorAll('[data-log]')) {
        const name = item.querySelector('h3').textContent;
        const key = item.dataset?.stage || name;
        if (groups.at(-1)?.key !== key) {
            const group = document.createElement('li'), details = document.createElement('details');
            const title = document.createElement('summary');
            details.open = true;
            details.append(title);
            group.append(details);
            item.before(group);
            groups.push({ key, name, details, title, count: 0 });
        }
        const group = groups.at(-1);
        group.title.textContent = name + ' · ' + (++group.count) + ' lần ghi';
        item.querySelector('h3').remove();
        const entry = document.createElement('article');
        entry.append(...item.childNodes);
        group.details.append(entry);
        item.remove();
    }
    const images = Array.from(document.querySelectorAll('main img'));
    let index = 0;
    const show = i => {
        index = (i + images.length) % images.length;
        viewer.querySelector('img').src = images[index].src;
        viewer.querySelector('output').textContent = (index + 1) + ' / ' + images.length;
    };
    viewer.querySelector('[data-prev]').onclick = () => show(index - 1);
    viewer.querySelector('[data-next]').onclick = () => show(index + 1);
    viewer.onkeydown = e => {
        if (e.key === 'ArrowLeft') show(index - 1);
        if (e.key === 'ArrowRight') show(index + 1);
    };
    images.forEach((img, i) => {
        img.tabIndex = 0;
        img.setAttribute('role', 'button');
        img.onclick = () => {
            show(i);
            viewer.showModal();
        };
        img.onkeydown = event => {
            if (['Enter', ' '].includes(event.key)) { event.preventDefault(); img.click(); }
        };
    });
    viewer.querySelector('button').onclick = () => viewer.close();
    if (!document.getElementById('printTrace')) return;
    document.getElementById('printTrace').onclick = () => window.print();
    window.addEventListener('beforeprint', () => {
        for (const g of groups) g.details.open = true;
    });
    const qr = new QRCode(0, 0);
    qr.addData(location.origin + location.pathname);
    qr.make();
    const count = qr.getModuleCount();
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = (count + 8) * 6;
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = 'white';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = 'black';
    for (let y = 0; y < count; y++) {
        for (let x = 0; x < count; x++) {
            if (qr.isDark(y, x)) ctx.fillRect((x + 4) * 6, (y + 4) * 6, 6, 6);
        }
    }
    document.getElementById('traceCode').append(canvas);
})();
