document.getElementById('loginForm').addEventListener('submit', async (event) => {
    event.preventDefault();
    const error = document.getElementById('loginError');
    error.classList.add('d-none');
    const payload = {
        username: document.getElementById('username').value.trim(),
        password: document.getElementById('password').value
    };
    const response = await fetch('/api/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
    });
    if (response.ok) {
        const body = await response.json();
        if (body.passwordChangeRequired) {
            document.getElementById('loginForm').classList.add('d-none');
            document.getElementById('passwordChangeForm').classList.remove('d-none');
            return;
        }
        location.href = '/dashboard';
        return;
    }
    const body = await response.json();
    error.textContent = body.message || 'Unable to login';
    error.classList.remove('d-none');
});

document.getElementById('passwordChangeForm').addEventListener('submit', async (event) => {
    event.preventDefault();
    const error = document.getElementById('passwordChangeError');
    error.classList.add('d-none');
    const response = await fetch('/api/auth/change-password', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            newPassword: document.getElementById('newLoginPassword').value,
            confirmPassword: document.getElementById('confirmLoginPassword').value
        })
    });
    if (response.ok) {
        location.href = '/dashboard';
        return;
    }
    const body = await response.json();
    error.textContent = body.message || 'Unable to update password';
    error.classList.remove('d-none');
});
