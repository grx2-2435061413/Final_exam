const CATEGORY_NAMES = {
    SCIENCE: '科普',
    ENT: '娱乐',
    EDU: '教育',
    DIGITAL: '数码',
    SPORTS: '体育',
    GAME: '游戏'
};
const CATEGORY_ORDER = ['SCIENCE', 'ENT', 'EDU', 'DIGITAL', 'SPORTS', 'GAME'];
const SHOP_CONTEXT = {
    SCIENCE: 'BOOKS',
    ENT: 'FOOD',
    EDU: 'BOOKS',
    DIGITAL: 'DIGITAL',
    SPORTS: 'SPORTS',
    GAME: 'DIGITAL'
};

function esc(value) {
    return String(value == null ? '' : value)
        .replaceAll('&', '&amp;')
        .replaceAll('<', '&lt;')
        .replaceAll('>', '&gt;')
        .replaceAll('"', '&quot;')
        .replaceAll("'", '&#039;');
}

function when(value) {
    if (!value) return '';
    return String(value).replace('T', ' ').slice(0, 19);
}

function categoryName(code) {
    return CATEGORY_NAMES[code] || code || '视频';
}

function adContext(category) {
    return SHOP_CONTEXT[category] || '';
}

async function api(path, options = {}) {
    const opts = { credentials: 'same-origin', ...options, headers: { ...(options.headers || {}) } };
    if (opts.body && typeof opts.body !== 'string') {
        opts.headers['Content-Type'] = 'application/json';
        opts.body = JSON.stringify(opts.body);
    }
    const response = await fetch(path, opts);
    const text = await response.text();
    let data = {};
    if (text) {
        try {
            data = JSON.parse(text);
        } catch (ignored) {
            data = {};
        }
    }
    if (!response.ok) {
        const error = new Error(data.error || '请求失败');
        error.status = response.status;
        error.code = data.code || null;
        throw error;
    }
    return data;
}

async function requireUser() {
    try {
        const me = await api('api/auth/me');
        if (me.type !== 'user') {
            location.replace('login.html');
            throw new Error('请先登录');
        }
        return me;
    } catch (error) {
        if (error.status === 401) {
            location.replace('login.html?returnUrl=' + encodeURIComponent(location.pathname + location.search));
        }
        throw error;
    }
}

async function requireAdmin() {
    try {
        return await api('api/admin/me');
    } catch (error) {
        if (error.status === 401) {
            location.replace('login.html?role=admin&returnUrl=' + encodeURIComponent(location.pathname + location.search));
        }
        throw error;
    }
}

async function logout() {
    try {
        await api('api/auth/logout', { method: 'POST' });
    } catch (ignored) {
        // The local session is still cleared on the next successful request.
    } finally {
        location.replace('login.html');
    }
}

async function adminLogout() {
    try {
        await api('api/auth/logout', { method: 'POST' });
    } catch (ignored) {
        // Ignore logout errors and return to the shared login page.
    } finally {
        location.replace('login.html?role=admin');
    }
}

function showMsg(el, text, ok = false) {
    if (!el) return;
    el.textContent = text || '';
    el.classList.toggle('ok', Boolean(ok));
}

function bindUserHeader(me) {
    const el = document.getElementById('userName');
    const phone = me.phone || me.uid || '';
    if (el) {
        el.textContent = phone ? phone + '用户' : (me.username || '用户');
        if (me.nickname) el.title = me.nickname;
    }
    const button = document.getElementById('userMenuBtn');
    const dropdown = document.getElementById('userDropdown');
    if (button && dropdown && !button.dataset.bound) {
        button.dataset.bound = '1';
        const close = () => {
            dropdown.classList.add('hidden');
            button.setAttribute('aria-expanded', 'false');
        };
        button.addEventListener('click', event => {
            event.stopPropagation();
            const open = dropdown.classList.contains('hidden');
            dropdown.classList.toggle('hidden', !open);
            button.setAttribute('aria-expanded', String(open));
        });
        document.addEventListener('click', event => {
            if (!dropdown.contains(event.target) && !button.contains(event.target)) close();
        });
        document.addEventListener('keydown', event => {
            if (event.key === 'Escape') close();
        });
        dropdown.querySelectorAll('a').forEach(link => {
            if (location.pathname.endsWith('/' + link.getAttribute('href'))) {
                link.classList.add('active');
            }
        });
    }
}

function coverHtml(v) {
    const code = v.content_category || '';
    const image = v.cover_url
        ? '<img class="cover-img" src="' + esc(v.cover_url) + '" alt="" onerror="this.style.display=\'none\'">'
        : '';
    return '<div class="card-cover cover-' + esc(code) + '"><span class="cover-label">' + esc(categoryName(code)) + '</span>' + image + '</div>';
}

function videoCard(v, meta) {
    return '<a class="video-card" href="video.html?id=' + encodeURIComponent(v.video_id) + '">'
        + coverHtml(v)
        + '<div class="card-body">'
        + '<div class="card-title">' + esc(v.title) + '</div>'
        + '<div class="card-desc">' + esc(v.summary || '') + '</div>'
        + '<div class="card-foot"><span class="category-tag">' + esc(categoryName(v.content_category)) + '</span>'
        + (meta ? '<span class="card-meta">' + esc(meta) + '</span>' : '') + '</div>'
        + '</div></a>';
}

function adCard(ad) {
    const image = ad.image_url
        ? '<img class="cover-img" src="' + esc(ad.image_url) + '" alt="" onerror="this.style.display=\'none\'">'
        : '';
    return '<a class="video-card ad-card" href="api/ad/click?requestId=' + encodeURIComponent(ad.request_id) + '" target="_blank" rel="noopener">'
        + '<div class="card-cover ad-cover">' + image + '<span class="ad-badge">广告</span></div>'
        + '<div class="card-body">'
        + '<div class="card-title">' + esc(ad.title || '广告') + '</div>'
        + '<div class="card-desc">' + esc(ad.description || '') + '</div>'
        + '<div class="card-foot"><span class="ad-note">广告</span><span class="card-meta">查看详情</span></div>'
        + '</div></a>';
}

function trackImpression(ad) {
    if (!ad || !ad.request_id) return;
    api('api/ad/impression', { method: 'POST', body: { request_id: ad.request_id, ad_id: ad.ad_id } }).catch(() => {});
}

async function requestAd(slotId, contextCategory) {
    let url = 'api/ad?slotId=' + encodeURIComponent(slotId);
    if (contextCategory) {
        url += '&contextCategory=' + encodeURIComponent(contextCategory);
    }
    try {
        return await api(url);
    } catch (error) {
        return null;
    }
}
