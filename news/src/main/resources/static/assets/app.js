const NEWS_CATEGORIES = [
    { code: 'HOME', name: '首页' },
    { code: 'TECH', name: '科技' },
    { code: 'EDU', name: '教育' },
    { code: 'FINANCE', name: '财经' },
    { code: 'INTL', name: '国际' },
    { code: 'SPORTS', name: '体育' },
    { code: 'ENT', name: '娱乐' }
];

const NEWS_CATEGORY_NAMES = {
    TECH: '科技', EDU: '教育', FINANCE: '财经', INTL: '国际', SPORTS: '体育', ENT: '娱乐'
};

const NEWS_AD_CONTEXT = {
    TECH: 'DIGITAL', EDU: 'BOOKS', FINANCE: 'BOOKS', INTL: 'BOOKS', SPORTS: 'SPORTS', ENT: 'FOOD'
};

function esc(value) {
    return String(value == null ? '' : value)
        .replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
        .replaceAll('"', '&quot;').replaceAll("'", '&#039;');
}

function money(value) {
    const n = Number(value);
    return Number.isFinite(n) ? n.toFixed(2) : '0.00';
}

function when(value) {
    if (!value) return '';
    return String(value).replace('T', ' ').slice(0, 16);
}

function newsCategoryName(code) {
    return NEWS_CATEGORY_NAMES[code] || code || '资讯';
}

async function api(path, options = {}) {
    const opts = { ...options, headers: { ...(options.headers || {}) } };
    const isForm = typeof FormData !== 'undefined' && opts.body instanceof FormData;
    if (opts.body && !isForm && typeof opts.body !== 'string') {
        opts.headers['Content-Type'] = 'application/json';
        opts.body = JSON.stringify(opts.body);
    }
    const response = await fetch(path, opts);
    const data = await response.json().catch(() => ({}));
    if (!response.ok) {
        const error = new Error(data.error || '请求失败');
        error.status = response.status;
        error.code = data.code;
        throw error;
    }
    return data;
}

async function requireUser() {
    try {
        const me = await api('api/auth/me');
        if (me.type !== 'user') {
            location.href = 'login.html';
            throw new Error('请先登录');
        }
        return me;
    } catch (error) {
        if (error.status === 401) {
            location.href = 'login.html?returnUrl=' + encodeURIComponent(location.pathname + location.search);
        }
        throw error;
    }
}

async function requireAdmin() {
    try {
        return await api('api/admin/me');
    } catch (error) {
        if (error.status === 401) {
            location.href = 'login.html?role=admin';
        }
        throw error;
    }
}

function logout() {
    api('api/auth/logout', { method: 'POST' }).finally(() => location.href = 'login.html');
}

function adminLogout() {
    api('api/auth/logout', { method: 'POST' }).finally(() => location.href = 'login.html?role=admin');
}

function showMsg(el, text, ok = false) {
    if (!el) return;
    el.textContent = text;
    el.classList.toggle('ok', ok);
}

function safeReturnUrl(value, role) {
    const fallback = role === 'admin' ? 'admin.html' : 'index.html';
    if (!value) return fallback;
    let url = String(value);
    if (url.startsWith('/')) url = url.slice(1);
    if (!url || url.startsWith('//') || url.includes('\\') || url.includes('\n') || url.includes('\r')) return fallback;
    if (role === 'admin') {
        return url.startsWith('admin.html') ? url : fallback;
    }
    if (url.startsWith('admin.html') || url.startsWith('login.html') || url.startsWith('register.html')) return fallback;
    return url;
}
