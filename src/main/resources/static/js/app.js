const ticketFields = [
    // These ids must match the input/select ids in dashboard.html.
    // saveTicket() loops over this list and creates the JSON request body.
    'customerName', 'customerPhone', 'customerEmail', 'customerAddress', 'productName',
    'productSerialNumber', 'serviceCategory', 'warrantyCompanyName',
    'warrantyCompanyEmail', 'warrantyClaimNumber', 'warrantyValidUntil',
    'maintenancePlanName', 'maintenanceDueDate', 'issueType', 'complaintDetails', 'priority',
    'assignedTechnicianId', 'expectedVisitDate', 'editRemarks'
];

const customerFields = [
    'customerName', 'customerPhone', 'customerEmail', 'alternatePhone',
    'addressLine', 'city', 'pincode', 'customerType', 'customerSource',
    'customerStatus', 'latestProductName', 'latestProductSerialNumber', 'notes'
];

const menuOptions = [
    ['DASHBOARD', 'Dashboard'],
    ['TICKETS', 'Raise Ticket'],
    ['CLOSE_TICKET', 'Close Ticket'],
    ['USER_MANAGEMENT', 'Administration'],
    ['REPORTS', 'Reports Menu'],
    ['REPORT_ALL_TICKETS', 'All Tickets Report'],
    ['REPORT_CATEGORY', 'Category Wise Report'],
    ['PRODUCT_UPLOAD', 'Sales Products'],
    ['ROLE_MASTER', 'Role Master'],
    ['CUSTOMERS', 'Customers'],
    ['ADD_TECHNICIANS', 'Add Technicians'],
    ['EDIT_HISTORY', 'Edit History']
];

let currentUser = null;
let closeModal = null;
let reopenModal = null;
let followUpModal = null;
let ticketDetailsModal = null;
let categoryModal = null;
let statusUpdateModal = null;
let currentStats = null;
let ticketReportPage = 0;
let allTicketReportPage = 0;
let usersReportPage = 0;
let ticketListPage = 0;
let customerPage = 0;
let technicianPage = 0;
let usersReportCache = [];
let ticketListCache = [];
let customerListCache = [];
let technicianListCache = [];
let customerProductsByPhone = {};
let customerProductsByCustomerId = {};
const rowsPerPage = 15;
let customerSuggestionTimer = null;
let customerSuggestionCache = [];
let customerProductCache = [];
let selectedTicketCustomerPhone = '';
let isTicketSaving = false;
let customerMasterSearchTimer = null;
let technicianMasterSearchTimer = null;

document.addEventListener('DOMContentLoaded', async () => {
    // This runs after the dashboard HTML is loaded in the browser.
    closeModal = modalController(document.getElementById('closeModal'));
    reopenModal = modalController(document.getElementById('reopenModal'));
    followUpModal = modalController(document.getElementById('followUpModal'));
    ticketDetailsModal = modalController(document.getElementById('ticketDetailsModal'));
    categoryModal = modalController(document.getElementById('categoryModal'));
    statusUpdateModal = modalController(document.getElementById('statusUpdateModal'));
    await loadCurrentUser();
    if (!currentUser) return;
    setDefaults();
    bindEvents();
    markRequiredFields();
    applyMenuAccess();
    showMenu(firstAllowedMenu());
    await loadInitialDashboardData();
    loadRoleMaster();
    applyMenuAccess();
});

async function loadInitialDashboardData() {
    // Do not allow one failed feature API to stop menu clicks and other screens.
    // Example: if reports fail, dashboard/raise ticket/close ticket should still work.
    const jobs = [
        ['dashboard counts', loadStats],
        ['technician list', loadTechnicians],
        ['ticket list', loadTickets],
        ['users', loadUsers],
        ['sales products', loadProducts],
        ['customers', loadCustomers],
        ['technicians master', loadTechnicianMaster],
        ['admin roles', loadAdminRoleTemplates],
        ['category report', loadTicketReport],
        ['all tickets report', loadAllTicketReport]
    ];
    const results = await Promise.allSettled(jobs.map(([, job]) => job()));
    results.forEach((result, index) => {
        if (result.status === 'rejected') {
            console.warn(`Unable to load ${jobs[index][0]}`, result.reason);
        }
    });
}

function modalController(element) {
    // Bootstrap comes from CDN. If the CDN is unavailable, this simple fallback
    // keeps Close Ticket and Follow-up popups working.
    if (window.bootstrap?.Modal) {
        return new bootstrap.Modal(element);
    }
    return {
        show() {
            element.classList.add('show');
            element.classList.remove('d-none');
            element.style.display = 'block';
            document.body.classList.add('modal-open');
        },
        hide() {
            element.classList.remove('show');
            element.classList.add('d-none');
            element.style.display = 'none';
            document.body.classList.remove('modal-open');
        }
    };
}

async function loadCurrentUser() {
    // Ask backend who is logged in. If session expired, go back to login.
    const response = await fetch('/api/auth/me');
    if (!response.ok) {
        location.href = '/login';
        return;
    }
    currentUser = await response.json();
    document.getElementById('currentUser').textContent = `${currentUser.fullName} (${currentUser.role})`;
    // Role-based UI hiding. Backend also protects these APIs, so this is for user experience.
    document.getElementById('adminPanel').classList.toggle('d-none', currentUser.role !== 'ADMIN');
    document.getElementById('ticketPanel').classList.toggle('d-none', currentUser.role === 'TECHNICIAN');
    document.getElementById('productPanel').classList.toggle('d-none', currentUser.role === 'TECHNICIAN');
    document.getElementById('roleMasterPanel').classList.toggle('d-none', currentUser.role !== 'ADMIN' || !hasMenuAccess('ROLE_MASTER'));
}

function bindEvents() {
    // Connect browser button/form actions to JavaScript functions.
    document.getElementById('logoutBtn').addEventListener('click', async () => {
        await fetch('/api/auth/logout', { method: 'POST' });
        location.href = '/login';
    });
    document.getElementById('ticketForm').addEventListener('submit', saveTicket);
    document.getElementById('customerName').addEventListener('input', handleCustomerAutocomplete);
    document.getElementById('customerPhone').addEventListener('input', handleCustomerAutocomplete);
    document.getElementById('productName').addEventListener('input', handleProductAutocomplete);
    document.getElementById('productName').addEventListener('focus', showProductsForFetchedCustomer);
    document.getElementById('productName').addEventListener('click', showProductsForFetchedCustomer);
    document.getElementById('resetTicketBtn').addEventListener('click', resetTicketForm);
    document.getElementById('serviceCategory').addEventListener('change', toggleServiceCategoryPanels);
    document.getElementById('searchForm').addEventListener('submit', async (event) => {
        event.preventDefault();
        await loadTickets();
    });
    document.getElementById('userForm').addEventListener('submit', createUser);
    document.getElementById('roleTemplateForm').addEventListener('submit', createRoleTemplate);
    document.getElementById('roleTemplateBaseRole').addEventListener('change', applyDefaultRoleTemplateAccess);
    document.getElementById('closeForm').addEventListener('submit', closeTicket);
    document.getElementById('reopenForm').addEventListener('submit', reopenTicket);
    document.getElementById('followUpForm').addEventListener('submit', saveFollowUp);
    document.getElementById('categoryForm').addEventListener('submit', updateServiceCategory);
    document.getElementById('categoryServiceCategory').addEventListener('change', toggleCategoryTechnician);
    document.getElementById('statusUpdateForm').addEventListener('submit', updateTicketStatus);
    document.getElementById('statusUpdateStatus').addEventListener('change', toggleStatusOtp);
    document.getElementById('statusCategoryServiceCategory').addEventListener('change', toggleStatusCategoryFields);
    document.getElementById('productUploadForm').addEventListener('submit', uploadProducts);
    document.getElementById('customerForm').addEventListener('submit', saveCustomer);
    document.getElementById('resetCustomerBtn').addEventListener('click', resetCustomerForm);
    document.getElementById('customerSearchForm').addEventListener('submit', async (event) => {
        event.preventDefault();
        await loadCustomers();
    });
    document.getElementById('customerSearchName').addEventListener('input', () => handleCustomerMasterSearch('name'));
    document.getElementById('customerSearchMobile').addEventListener('input', () => handleCustomerMasterSearch('mobile'));
    document.getElementById('technicianForm').addEventListener('submit', saveTechnician);
    document.getElementById('resetTechnicianBtn').addEventListener('click', resetTechnicianForm);
    document.getElementById('technicianSearchForm').addEventListener('submit', async (event) => {
        event.preventDefault();
        await loadTechnicianMaster();
    });
    document.getElementById('technicianSearchText').addEventListener('input', handleTechnicianMasterSearch);
    document.getElementById('accessUserSearchForm').addEventListener('submit', async (event) => {
        event.preventDefault();
        await loadSelectedUserForAccess(valueOf('accessUsernameSearch'));
    });
    document.getElementById('statusUserSearchForm').addEventListener('submit', async (event) => {
        event.preventDefault();
        await loadSelectedUserForStatus(valueOf('statusUsernameSearch'));
    });
    document.getElementById('accessUsernameSearch').addEventListener('input', () => searchUsernames('accessUsernameSearch', 'accessUsernameSuggestions'));
    document.getElementById('statusUsernameSearch').addEventListener('input', () => searchUsernames('statusUsernameSearch', 'statusUsernameSuggestions'));
    document.getElementById('ticketReportForm').addEventListener('submit', async (event) => {
        event.preventDefault();
        await refreshTicketReport();
    });
    document.getElementById('allTicketReportForm').addEventListener('submit', async (event) => {
        event.preventDefault();
        await refreshAllTicketReport();
    });
    ['reportServiceCategory', 'reportFromDate', 'reportToDate'].forEach(id => {
        document.getElementById(id).addEventListener('change', refreshTicketReport);
    });
    ['allReportFromDate', 'allReportToDate'].forEach(id => {
        document.getElementById(id).addEventListener('change', refreshAllTicketReport);
    });
    document.querySelectorAll('[data-report-target]').forEach(button => {
        button.addEventListener('click', () => showReportSection(button.dataset.reportTarget));
    });
    document.querySelectorAll('[data-user-target]').forEach(button => {
        button.addEventListener('click', () => showUserSection(button.dataset.userTarget));
    });
    document.querySelectorAll('[data-target-menu]').forEach(button => {
        button.addEventListener('click', (event) => {
            event.preventDefault();
            showMenu(button.dataset.targetMenu);
        });
    });
    document.querySelectorAll('[data-bs-dismiss="modal"]').forEach(button => {
        button.addEventListener('click', () => {
            const modalId = button.closest('.modal')?.id;
            if (modalId === 'closeModal') closeModal.hide();
            if (modalId === 'reopenModal') reopenModal.hide();
            if (modalId === 'followUpModal') followUpModal.hide();
            if (modalId === 'ticketDetailsModal') ticketDetailsModal.hide();
            if (modalId === 'categoryModal') categoryModal.hide();
            if (modalId === 'statusUpdateModal') statusUpdateModal.hide();
        });
    });
    document.getElementById('newRole').addEventListener('change', applyDefaultMenuAccessForRole);
}

function handleCustomerAutocomplete(event) {
    // This runs while employee types customer name or mobile number in Raise Ticket.
    // Existing customer details are searched and filled automatically when a match is selected.
    const searchText = event.target.value.trim();
    const typedField = event.target.id;
    clearTimeout(customerSuggestionTimer);
    if (searchText.length < 2) {
        fillCustomerSuggestionLists([]);
        return;
    }
    customerSuggestionTimer = setTimeout(async () => {
        try {
            const customers = await fetchJson(`/api/customers?search=${encodeURIComponent(searchText)}`);
            customerSuggestionCache = customers;
            fillCustomerSuggestionLists(customers);
            const selectedCustomer = findSelectedCustomer(searchText, typedField);
            if (selectedCustomer) {
                applyCustomerToTicketForm(selectedCustomer);
            }
        } catch (error) {
            fillCustomerSuggestionLists([]);
        }
    }, 250);
}

function fillCustomerSuggestionLists(customers) {
    // Datalist creates the browser dropdown under the input box.
    document.getElementById('customerNameSuggestions').innerHTML = customers.map(customer => `
        <option value="${escapeHtml(customer.customerName)}">${escapeHtml(customer.customerPhone || '')}</option>
    `).join('');
    document.getElementById('customerPhoneSuggestions').innerHTML = customers.map(customer => `
        <option value="${escapeHtml(customer.customerPhone)}">${escapeHtml(customer.customerName || '')}</option>
    `).join('');
}

function findSelectedCustomer(searchText, typedField) {
    const normalizedSearch = searchText.trim().toLowerCase();
    return customerSuggestionCache.find(customer => {
        const name = (customer.customerName || '').trim().toLowerCase();
        const phone = (customer.customerPhone || '').trim().toLowerCase();
        return typedField === 'customerPhone' ? phone === normalizedSearch : name === normalizedSearch;
    });
}

function applyCustomerToTicketForm(customer) {
    // First step only fills customer details. Product details are loaded when employee clicks Product.
    document.getElementById('customerName').value = customer.customerName || '';
    document.getElementById('customerPhone').value = customer.customerPhone || '';
    document.getElementById('customerEmail').value = customer.customerEmail || '';
    document.getElementById('customerAddress').value = customer.addressLine || '';
    document.getElementById('productName').value = '';
    document.getElementById('productSerialNumber').value = '';
    selectedTicketCustomerPhone = customer.customerPhone || '';
    customerProductCache = [];
    fillProductSuggestionList([]);
}

async function showProductsForFetchedCustomer() {
    // Product dropdown is loaded only after customer details are fetched and employee clicks Product.
    selectedTicketCustomerPhone = selectedTicketCustomerPhone || valueOf('customerPhone');
    await loadProductsForTicketCustomer(selectedTicketCustomerPhone);
}

async function loadProductsForTicketCustomer(phone) {
    // One customer can have many company products. This loads only that customer's products.
    if (!phone) {
        customerProductCache = [];
        fillProductSuggestionList([]);
        return;
    }
    try {
        customerProductCache = await fetchJson(`/api/products/customer?phone=${encodeURIComponent(phone)}`);
        fillProductSuggestionList(customerProductCache);
    } catch (error) {
        customerProductCache = [];
        fillProductSuggestionList([]);
    }
}

function fillProductSuggestionList(products) {
    document.getElementById('productNameSuggestions').innerHTML = products.map(product => `
        <option value="${escapeHtml(product.productName)}">${escapeHtml(product.productSerialNumber || 'No serial')}</option>
    `).join('');
}

function handleProductAutocomplete(event) {
    // When employee selects a known product name, fill serial number automatically.
    const selectedProductName = event.target.value.trim().toLowerCase();
    const selected = customerProductCache.find(product =>
        (product.productName || '').trim().toLowerCase() === selectedProductName
    );
    if (selected) {
        document.getElementById('productSerialNumber').value = selected.productSerialNumber || '';
    }
}

function setDefaults() {
    const visitDate = new Date();
    visitDate.setDate(visitDate.getDate() + 1);
    document.getElementById('expectedVisitDate').value = visitDate.toISOString().slice(0, 10);
    const today = new Date();
    const financialYearStart = today.getMonth() >= 3 ? new Date(today.getFullYear(), 3, 1) : new Date(today.getFullYear() - 1, 3, 1);
    ['reportFromDate', 'allReportFromDate'].forEach(id => document.getElementById(id).value = formatDateInput(financialYearStart));
    ['reportToDate', 'allReportToDate'].forEach(id => document.getElementById(id).value = formatDateInput(today));
    toggleServiceCategoryPanels();
}

async function loadStats() {
    // Load dashboard number cards from /api/tickets/dashboard.
    const stats = currentUser.role === 'ADMIN'
        ? await fetchJson('/api/tickets/dashboard')
        : dashboardStatsForCurrentRole(await fetchJson('/api/tickets'));
    currentStats = stats;
    const cards = dashboardCardsForRole(stats);
    document.getElementById('statsGrid').innerHTML = cards.map(([label, value, code]) => `
        <div class="stat-card">
            <div class="stat-icon">${code}</div>
            <span>${label}</span>
            <strong>${value}</strong>
        </div>
    `).join('');
    renderReports();
    renderStatusChart();
    renderDashboardPie();
}

function dashboardStatsForCurrentRole(tickets) {
    const today = new Date().toISOString().slice(0, 10);
    const roleTickets = currentUser.role === 'EMPLOYEE'
        ? tickets.filter(ticket => ticket.raisedBy?.username === currentUser.username)
        : tickets;
    const count = status => roleTickets.filter(ticket => ticket.status === status).length;
    return {
        newTickets: count('NEW'),
        assignedTickets: count('ASSIGNED'),
        inProgressTickets: count('IN_PROGRESS'),
        closedTickets: count('RESOLVED') + count('CLOSED'),
        createdToday: roleTickets.filter(ticket => String(ticket.createdAt || '').startsWith(today)).length,
        activeTickets: roleTickets.filter(ticket => !isResolvedStatus(ticket.status)).length
    };
}

function dashboardCardsForRole(stats) {
    if (currentUser.role === 'TECHNICIAN') {
        return [
            ['Assigned to you', stats.assignedTickets, 'ASN'],
            ['Work started', stats.inProgressTickets, 'WRK'],
            ['Need OTP resolution', stats.activeTickets, 'OTP'],
            ['Resolved by you', stats.closedTickets, 'RSL']
        ];
    }
    if (currentUser.role === 'EMPLOYEE') {
        return [
            ['Raised today', stats.createdToday, 'TOD'],
            ['Pending assignment', stats.newTickets, 'NEW'],
            ['With technician', stats.assignedTickets + stats.inProgressTickets, 'FLW'],
            ['Resolved', stats.closedTickets, 'RSL']
        ];
    }
    return [
        ['New', stats.newTickets, 'NEW'],
        ['Assigned', stats.assignedTickets, 'ASN'],
        ['In progress', stats.inProgressTickets, 'WRK'],
        ['Resolved', stats.closedTickets, 'RSL'],
        ['Created today', stats.createdToday, 'TOD'],
        ['Active', stats.activeTickets, 'ACT']
    ];
}

async function loadTechnicians() {
    // Employees/admins need technician list for assignment.
    // Technicians do not assign tickets, so no need to call this API for them.
    if (currentUser.role === 'TECHNICIAN') return;
    const technicians = await fetchJson('/api/admin/users/technicians');
    const select = document.getElementById('assignedTechnicianId');
    select.innerHTML = '<option value="">Assign later</option>' + technicians.map(user =>
        `<option value="${user.id}">${escapeHtml(user.fullName)}</option>`
    ).join('');
    const followUpSelect = document.getElementById('followUpTechnicianId');
    followUpSelect.innerHTML = '<option value="">Keep same technician</option>' + technicians.map(user =>
        `<option value="${user.id}">${escapeHtml(user.fullName)}</option>`
    ).join('');
    const reopenSelect = document.getElementById('reopenTechnicianId');
    reopenSelect.innerHTML = '<option value="">Assign later</option>' + technicians.map(user =>
        `<option value="${user.id}">${escapeHtml(user.fullName)}</option>`
    ).join('');
    const categorySelect = document.getElementById('categoryTechnicianId');
    if (categorySelect) {
        categorySelect.innerHTML = '<option value="">Assign technician after category check</option>' + technicians.map(user =>
            `<option value="${user.id}">${escapeHtml(user.fullName)}</option>`
        ).join('');
    }
    const statusCategorySelect = document.getElementById('statusCategoryTechnicianId');
    if (statusCategorySelect) {
        statusCategorySelect.innerHTML = '<option value="">Assign technician after category check</option>' + technicians.map(user =>
            `<option value="${user.id}">${escapeHtml(user.fullName)}</option>`
        ).join('');
    }
}

async function loadTickets() {
    // Build query string for optional search and status filters.
    const params = new URLSearchParams();
    addParam(params, 'search', valueOf('searchText'));
    addParam(params, 'status', valueOf('searchStatus'));
    ticketListCache = await fetchJson(`/api/tickets?${params}`);
    ticketListPage = 0;
    renderTicketListPage();
}

function renderTicketListPage(page = ticketListPage) {
    ticketListPage = Math.max(page, 0);
    const start = ticketListPage * rowsPerPage;
    const pageTickets = ticketListCache.slice(start, start + rowsPerPage);
    const ticketHtml = pageTickets.length ? `
        <div class="report-table-wrap compact-ticket-table-wrap">
            <table class="table report-table compact-ticket-table">
                <thead>
                    <tr>
                        <th>Service No</th>
                        <th>Name</th>
                        <th>Mobile No</th>
                        <th>Service Category</th>
                        <th>Status</th>
                        <th>Action</th>
                    </tr>
                </thead>
                <tbody>${pageTickets.map(ticketCard).join('')}</tbody>
            </table>
        </div>
    ` : '<div class="empty-state">No tickets found for this filter.</div>';
    document.getElementById('ticketList').innerHTML = ticketHtml;
    renderClientPagination('ticketListPagination', ticketListCache.length, ticketListPage, showTicketListPage);
}

function showTicketListPage(page) {
    renderTicketListPage(page);
}

function ticketCard(ticket) {
    // Convert one ticket JSON object into one visible card in the dashboard.
    return `
        <tr>
            <td><strong>${escapeHtml(ticket.serviceNumber || `#${ticket.id}`)}</strong></td>
            <td>${escapeHtml(ticket.customerName)}</td>
            <td>${escapeHtml(ticket.customerPhone)}</td>
            <td>${categoryChangeButton(ticket)}</td>
            <td>${badge(ticket.status)}</td>
            <td>
                ${statusUpdateControls(ticket)}
                <div class="ticket-history d-none" data-ticket-history="${ticket.id}"></div>
            </td>
        </tr>
    `;
}

function statusUpdateControls(ticket) {
    return `
        <div class="ticket-actions compact-ticket-actions">
            <button class="btn btn-sm btn-primary" type="button" onclick="showStatusUpdateModal(${ticket.id})">Update</button>
            <button class="btn btn-sm btn-soft-primary" type="button" onclick="viewTicketLogs(${ticket.id}, this)">View Logs</button>
        </div>
    `;
}

function showStatusUpdateModal(ticketId, openCategoryPanel = false) {
    const ticket = ticketListCache.find(item => Number(item.id) === Number(ticketId));
    document.getElementById('statusUpdateForm').reset();
    document.getElementById('statusUpdateTicketId').value = ticketId;
    document.getElementById('statusUpdateContext').innerHTML = `
        <strong>${escapeHtml(ticket?.serviceNumber || `#${ticketId}`)}</strong>
        <span>Current status: ${statusLabel(ticket?.status || 'NEW')} | ${escapeHtml(ticket?.customerName || '')}</span>
    `;
    document.querySelectorAll('#statusUpdateStatus option[data-admin-only="true"]').forEach(option => {
        option.hidden = currentUser.role !== 'ADMIN';
        option.disabled = currentUser.role !== 'ADMIN';
    });
    document.getElementById('statusUpdateCategoryButton')
        .classList.toggle('d-none', !['ADMIN', 'EMPLOYEE'].includes(currentUser.role));
    setStatusCategoryFields(ticket, true);
    document.getElementById('statusUpdateStatus').value = isResolvedStatus(ticket?.status) ? 'REOPENED' : normalizedActionStatus(ticket?.status);
    toggleStatusOtp();
    statusUpdateModal.show();
    if (openCategoryPanel && ['ADMIN', 'EMPLOYEE'].includes(currentUser.role)) {
        openCategoryFromStatusUpdate();
    }
}

function openCategoryFromStatusUpdate() {
    const ticketId = valueOf('statusUpdateTicketId');
    const ticket = ticketListCache.find(item => Number(item.id) === Number(ticketId));
    if (!ticket) {
        alert('Ticket details are not loaded. Please refresh and try again.');
        return;
    }
    const panel = document.getElementById('statusCategoryPanel');
    const willOpen = panel.classList.contains('d-none');
    if (willOpen) {
        setStatusCategoryFields(ticket, false);
    }
    panel.classList.toggle('d-none', !willOpen);
    document.getElementById('statusUpdateCategoryArrow').textContent = willOpen ? 'v' : '>';
}

function setStatusCategoryFields(ticket, closePanel) {
    if (closePanel) {
        document.getElementById('statusCategoryPanel').classList.add('d-none');
        document.getElementById('statusUpdateCategoryArrow').textContent = '>';
    }
    document.getElementById('statusCategoryServiceCategory').value = ticket?.serviceCategory || 'SERVICE';
    document.getElementById('statusCategoryTechnicianId').value = ticket?.assignedTechnician?.id || '';
    document.getElementById('statusCategoryExpectedVisitDate').value = ticket?.expectedVisitDate || '';
    document.getElementById('statusCategoryWarrantyClaimNumber').value = ticket?.warrantyClaimNumber || '';
    document.getElementById('statusCategoryRemarks').value = '';
    toggleStatusCategoryFields();
}

function toggleStatusCategoryFields() {
    const category = valueOf('statusCategoryServiceCategory');
    const technician = document.getElementById('statusCategoryTechnicianId');
    const expectedDate = document.getElementById('statusCategoryExpectedVisitDate');
    const claimNumber = document.getElementById('statusCategoryWarrantyClaimNumber');
    const needsExpectedDate = category === 'SERVICE' || category === 'MAINTENANCE';
    technician.classList.toggle('d-none', category === 'WARRANTY');
    expectedDate.classList.toggle('d-none', !needsExpectedDate);
    claimNumber.classList.toggle('d-none', category !== 'WARRANTY');
    if (!needsExpectedDate) {
        expectedDate.value = '';
    }
    if (category !== 'WARRANTY') {
        claimNumber.value = '';
    }
}

function normalizedActionStatus(status) {
    if (status === 'NEW' || status === 'ASSIGNED') return 'PENDING';
    if (status === 'VISIT_LOGGED') return 'WORKAROUND';
    return status || 'PENDING';
}

function toggleStatusOtp() {
    const status = valueOf('statusUpdateStatus');
    document.getElementById('statusUpdateOtp').classList.toggle('d-none', status !== 'RESOLVED');
}

async function updateTicketStatus(event) {
    event.preventDefault();
    const ticketId = valueOf('statusUpdateTicketId');
    const status = valueOf('statusUpdateStatus');
    const remarks = valueOf('statusUpdateRemarks').trim();
    const otp = valueOf('statusUpdateOtp').trim();
    const categoryPanelOpen = !document.getElementById('statusCategoryPanel').classList.contains('d-none');
    const categoryRemarks = valueOf('statusCategoryRemarks').trim();
    const shouldUpdateAction = Boolean(remarks || otp);
    const shouldUpdateCategory = categoryPanelOpen;
    if (!shouldUpdateAction && !shouldUpdateCategory) {
        alert('Enter action remarks, or click Change Service Category > to update category.');
        document.getElementById('statusUpdateRemarks').focus();
        return;
    }
    if (shouldUpdateAction && !remarks) {
        alert('Remarks are required for every status update.');
        document.getElementById('statusUpdateRemarks').focus();
        return;
    }
    if (shouldUpdateAction && status === 'RESOLVED' && !otp) {
        alert('OTP is required for resolved status.');
        document.getElementById('statusUpdateOtp').classList.remove('d-none');
        document.getElementById('statusUpdateOtp').focus();
        return;
    }
    if (shouldUpdateCategory && !categoryRemarks) {
        alert('Category change remarks are required.');
        document.getElementById('statusCategoryRemarks').focus();
        return;
    }
    if (shouldUpdateCategory && ['SERVICE', 'MAINTENANCE'].includes(valueOf('statusCategoryServiceCategory')) && !valueOf('statusCategoryExpectedVisitDate')) {
        alert('Expected visit date is required for service or maintenance.');
        document.getElementById('statusCategoryExpectedVisitDate').focus();
        return;
    }
    const button = event.submitter || event.target.querySelector('button[type="submit"]');
    await withButtonLoading(button, 'Updating...', async () => {
        if (shouldUpdateCategory) {
            const categoryResponse = await fetch(`/api/tickets/${ticketId}/category`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    serviceCategory: valueOf('statusCategoryServiceCategory'),
                    assignedTechnicianId: valueOf('statusCategoryTechnicianId') ? Number(valueOf('statusCategoryTechnicianId')) : null,
                    expectedVisitDate: valueOf('statusCategoryExpectedVisitDate') || null,
                    warrantyClaimNumber: valueOf('statusCategoryWarrantyClaimNumber') || null,
                    remarks: categoryRemarks
                })
            });
            if (!categoryResponse.ok) {
                alert(await errorMessage(categoryResponse, 'Unable to update service category.'));
                return;
            }
        }
        if (shouldUpdateAction) {
            const response = await fetch(`/api/tickets/${ticketId}/status`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    status,
                    remarks,
                    closureOtp: otp || null
                })
            });
            if (!response.ok) {
                const message = await errorMessage(response, 'Unable to update ticket status.');
                alert(message.includes('Enter correct OTP') ? 'Enter correct OTP' : message);
                return;
            }
        }
        statusUpdateModal.hide();
        await Promise.all([loadStats(), loadTickets(), loadTicketReport(), loadAllTicketReport()]);
    });
}

async function viewTicketLogs(ticketId, button) {
    await withButtonLoading(button, 'Loading...', async () => {
        const logs = await fetchJson(`/api/tickets/${ticketId}/follow-ups`);
        const ticket = ticketListCache.find(item => Number(item.id) === Number(ticketId));
        document.querySelector('#ticketDetailsModal .modal-title').textContent = 'Ticket update logs';
        document.getElementById('ticketDetailsModalBody').innerHTML = ticketLogsHtml(logs, ticket);
        ticketDetailsModal.show();
    });
}

function ticketLogsHtml(logs, ticket) {
    if (!logs.length) {
        return `
            <div class="detail-grid mb-3">
                <div><span>Current Status</span><strong>${badge(ticket?.status || 'NEW')}</strong></div>
            </div>
            <div class="empty-state">No update logs recorded yet.</div>
        `;
    }
    return `
        <div class="ticket-history report-history-modal">
            <div class="detail-grid mb-3">
                <div><span>Current Status</span><strong>${badge(ticket?.status || 'NEW')}</strong></div>
                <div><span>Service No</span><strong>${escapeHtml(ticket?.serviceNumber || 'Not available')}</strong></div>
            </div>
            <div class="mini-label">All Status Updates</div>
            <div class="history-timeline">
                ${logs.map(log => `
                    <article class="followup-row">
                        <strong>${escapeHtml(log.reason || 'Status update')} | ${formatDateTime(log.createdAt)}</strong>
                        <p><strong>Updated by:</strong> ${escapeHtml(log.followUpBy?.fullName || log.followUpBy?.username || 'Not recorded')}</p>
                        <p><strong>Remarks:</strong> ${escapeHtml(log.notes || log.technicianUpdate || 'No remarks')}</p>
                        <p><strong>Technician:</strong> ${escapeHtml(log.previousTechnician?.fullName || 'Not assigned')}</p>
                    </article>
                `).join('')}
            </div>
        </div>
    `;
}

function showTicketDetails(ticketId) {
    const ticket = ticketListCache.find(item => item.id === ticketId);
    if (!ticket) return;
    const raisedBy = ticket.raisedBy?.fullName || ticket.raisedBy?.username || 'Not recorded';
    const raisedByContact = ticket.raisedBy?.mobileNumber || ticket.raisedBy?.email || 'Contact not recorded';
    const technician = ticket.assignedTechnician?.fullName || 'Not assigned';
    const closedBy = ticket.closedBy?.fullName || ticket.closedByUsername || 'Not closed';
    const closedByRole = ticket.closedByRole || ticket.closedBy?.role || 'Not closed';
    document.querySelector('#ticketDetailsModal .modal-title').textContent = 'Ticket details';
    document.getElementById('ticketDetailsModalBody').innerHTML = `
        <div class="ticket-detail-report">
            ${ticketDetailRow('Service No', ticket.serviceNumber || `#${ticket.id}`)}
            ${ticketDetailRow('Customer', ticket.customerName)}
            ${ticketDetailRow('Mobile', ticket.customerPhone)}
            ${ticketDetailRow('Email', ticket.customerEmail || 'Not set')}
            ${ticketDetailRow('Address', ticket.customerAddress || 'Address not set')}
            ${ticketDetailRow('Product', ticket.productName)}
            ${ticketDetailRow('Serial No', ticket.productSerialNumber || 'No serial')}
            ${ticketDetailRow('Category', ticket.serviceCategory)}
            ${ticketDetailRow('Issue Type', ticket.issueType)}
            ${ticketDetailRow('Priority', ticket.priority)}
            ${ticketDetailRow('Complaint', ticket.complaintDetails)}
            ${ticketDetailRow('Service Details', serviceSummary(ticket))}
            ${ticketDetailRow('Raised By', raisedBy)}
            ${ticketDetailRow('Raised User Mobile', raisedByContact)}
            ${ticketDetailRow('Technician', technician)}
            ${ticketDetailRow('Resolved By', `${closedBy} (${closedByRole})`)}
            ${ticketDetailRow('Resolved At', ticket.closedAt ? formatDate(ticket.closedAt) : 'Not resolved')}
            ${ticketDetailRow('Reopen Count', ticket.reopenCount || 0)}
            ${ticket.reopenedAt ? ticketDetailRow('Last Reopened At', formatDate(ticket.reopenedAt)) : ''}
            ${ticket.reopenedByUsername ? ticketDetailRow('Last Reopened By', `${ticket.reopenedByUsername} (${ticket.reopenedByRole || 'Role not recorded'})`) : ''}
            ${ticket.reopenReason ? ticketDetailRow('Reopen Reason', ticket.reopenReason) : ''}
            ${ticketDetailRow('Expected Visit', ticket.expectedVisitDate || 'Pending')}
            ${ticketDetailRow('Follow-ups', ticket.followUpCount || 0)}
            ${ticket.lastFollowUpAt ? ticketDetailRow('Last Follow-up', formatDate(ticket.lastFollowUpAt)) : ''}
            ${ticketDetailRow('Email Notification', ticket.emailNotificationSent ? 'Sent' : 'Pending')}
            ${ticketDetailRow('WhatsApp Notification', ticket.whatsappNotificationSent ? 'Sent' : 'Pending')}
            ${ticketDetailRow('SMS Notification', ticket.smsNotificationSent ? 'Sent' : 'Pending')}
            ${ticket.serviceCategory === 'WARRANTY' ? ticketDetailRow('Warranty Company', ticket.warrantyCompanyName || 'Not set') : ''}
            ${ticket.serviceCategory === 'WARRANTY' ? ticketDetailRow('Warranty Company Status', ticket.warrantyCompanyNotified ? 'Informed' : 'Pending') : ''}
        </div>
    `;
    ticketDetailsModal.show();
}

function ticketDetailRow(label, value) {
    return `
        <div class="ticket-detail-row">
            <span>${escapeHtml(label)}</span>
            <strong>${escapeHtml(String(value ?? 'Not set'))}</strong>
        </div>
    `;
}

async function loadVisibleTicketHistories(tickets) {
    // History is loaded only when the user clicks Edit History.
    // This keeps the Close Ticket queue compact and fast.
}

async function toggleTicketHistory(ticketId, button) {
    const container = document.querySelector(`[data-ticket-history="${ticketId}"]`);
    if (!container) return;
    if (!container.dataset.loaded) {
        await withButtonLoading(button, 'Loading...', () => loadTicketHistory(ticketId, true));
    }
    container.classList.toggle('d-none');
}

async function loadTicketHistory(ticketId, keepHidden) {
    const histories = await fetchJson(`/api/tickets/${ticketId}/history`);
    renderTicketHistory(ticketId, histories);
    document.querySelectorAll(`[data-ticket-history="${ticketId}"]`).forEach(container => {
        container.dataset.loaded = 'true';
        container.classList.toggle('d-none', keepHidden);
    });
}

function renderTicketHistory(ticketId, histories) {
    document.querySelectorAll(`[data-ticket-history="${ticketId}"]`).forEach(container => {
        if (!histories.length) {
            container.innerHTML = '<div class="history-empty">No edit history. Original ticket data is unchanged.</div>';
            return;
        }
        container.innerHTML = `
            <details class="history-panel" open>
                <summary>Edit history (${histories.length})</summary>
                <div class="history-timeline">
                    ${histories.map((history, index) => historyTimelineItem(history, index)).join('')}
                </div>
            </details>
        `;
    });
}

function historyTimelineItem(history, index) {
    const user = history.modifiedBy?.fullName || history.modifiedBy?.username || 'Unknown user';
    const date = formatHistoryDate(history.modifiedAt);
    const time = formatHistoryTime(history.modifiedAt);
    const comparison = historyComparison(history.oldData, history.newData);
    return `
        <article class="history-step">
            <div class="history-date">
                <span>${escapeHtml(date)}</span>
                <strong>${escapeHtml(time)}</strong>
            </div>
            <div class="history-line">
                <span class="history-dot">${index === 0 ? '●' : '✓'}</span>
            </div>
            <div class="history-content">
                <div class="history-title-row">
                    <strong>Ticket Modified</strong>
                    <span>${escapeHtml(user)}</span>
                </div>
                <p>${escapeHtml(history.editRemarks)}</p>
                <details class="history-change-details">
                    <summary>See changed fields (${comparison.changedCount})</summary>
                    ${comparison.reportHtml}
                </details>
            </div>
        </article>
    `;
}

function historyComparison(oldData, newData) {
    const oldMap = historyDataMap(oldData);
    const newMap = historyDataMap(newData);
    const keys = [...new Set([...Object.keys(oldMap), ...Object.keys(newMap)])];
    const changedRows = keys.map(key => {
        const oldValue = oldMap[key] || 'Not set';
        const newValue = newMap[key] || 'Not set';
        const changed = oldValue !== newValue;
        return changed ? historyChangeRow(key, oldValue, newValue) : '';
    }).filter(Boolean);
    return {
        changedCount: changedRows.length,
        reportHtml: changedRows.length ? `
            <div class="history-report-wrap">
                <table class="history-report-table">
                    <thead>
                        <tr>
                            <th>Field</th>
                            <th>Old value</th>
                            <th>New value</th>
                        </tr>
                    </thead>
                    <tbody>${changedRows.join('')}</tbody>
                </table>
            </div>
        ` : '<div class="history-empty">No field values changed.</div>'
    };
}

function historyDataMap(data) {
    return String(data || '').split('\n').reduce((map, line) => {
        const separator = line.indexOf(':');
        if (separator <= 0) return map;
        const key = line.slice(0, separator).trim();
        const value = line.slice(separator + 1).trim();
        map[key] = value || 'Not set';
        return map;
    }, {});
}

function historyChangeRow(key, oldValue, newValue) {
    return `
        <tr>
            <td>${escapeHtml(key)}</td>
            <td class="history-old-value">${escapeHtml(oldValue)}</td>
            <td class="history-new-value">${escapeHtml(newValue)}</td>
        </tr>
    `;
}

async function loadProducts() {
    // Sales product data is only for admin/employee maintenance follow-up.
    if (!currentUser || currentUser.role === 'TECHNICIAN') return;
    const products = await fetchJson('/api/products');
    document.getElementById('productList').innerHTML = products.length ? products.map(productCard).join('') :
        '<div class="empty-state">No sales product records uploaded yet.</div>';
}

async function loadCustomers() {
    if (!currentUser || currentUser.role === 'TECHNICIAN') return;
    const params = new URLSearchParams();
    const nameInput = document.getElementById('customerSearchName');
    const mobileInput = document.getElementById('customerSearchMobile');
    const name = nameInput?.value.trim() || '';
    const mobile = mobileInput?.value.trim() || '';
    // Empty search means "show all customers".
    // If admin/employee types name or mobile, backend returns only matching profiles.
    if (name) params.set('name', name);
    if (mobile) params.set('mobile', mobile);
    customerListCache = await fetchJson(`/api/customers?${params}`);
    await loadCustomerProductReports(customerListCache);
    customerPage = 0;
    renderCustomerPage();
}

async function loadCustomerProductReports(customers) {
    customerProductsByPhone = {};
    customerProductsByCustomerId = {};
    await Promise.allSettled((customers || []).map(async customer => {
        const phone = customer.customerPhone || '';
        if (!phone) return;
        const products = await fetchJson(`/api/products/customer?phone=${encodeURIComponent(phone)}`);
        customerProductsByCustomerId[customer.id] = products || [];
        customerProductsByPhone[phone] = products.map(product => productLabel(product));
    }));
}

function handleCustomerMasterSearch(type) {
    // Auto display customer profiles while typing in either name search or mobile search.
    if (type === 'name') {
        document.getElementById('customerSearchMobile').value = '';
    } else {
        document.getElementById('customerSearchName').value = '';
    }
    clearTimeout(customerMasterSearchTimer);
    customerMasterSearchTimer = setTimeout(loadCustomers, 250);
}

function renderCustomerPage(page = customerPage) {
    customerPage = Math.max(page, 0);
    const start = customerPage * rowsPerPage;
    const customers = customerListCache.slice(start, start + rowsPerPage);
    document.getElementById('customerList').innerHTML = customers.length ? customers.map(customerCard).join('') :
        '<div class="empty-state">No customer profile found for this search.</div>';
    renderClientPagination('customerPagination', customerListCache.length, customerPage, renderCustomerPage);
}

function customerCard(customer) {
    const productList = customerProductsByPhone[customer.customerPhone] || [];
    return `
        <article class="customer-card compact-customer-card">
            <div>
                <div class="ticket-title">
                    <strong>${escapeHtml(customer.customerName)}</strong>
                </div>
                <p>${escapeHtml(customer.customerPhone)}</p>
            </div>
            <div class="ticket-actions">
                <button class="btn btn-sm btn-soft-primary" type="button" onclick="showCustomerDetails(${customer.id})">Read More</button>
            </div>
        </article>
    `;
}

function productLabel(product) {
    const serial = product.productSerialNumber ? ` (${product.productSerialNumber})` : '';
    return `${product.productName || 'Unnamed product'}${serial}`;
}

function showCustomerDetails(customerId) {
    const customer = customerListCache.find(item => Number(item.id) === Number(customerId));
    if (!customer) return;
    const products = customerProductsByCustomerId[customer.id] || [];
    const productList = products.map(productLabel);
    document.querySelector('#ticketDetailsModal .modal-title').textContent = 'Customer profile details';
    document.getElementById('ticketDetailsModalBody').innerHTML = `
        <div class="customer-profile-modal">
            <div class="profile-summary">
                <div>
                    <span class="mini-label">Customer Name</span>
                    <strong>${escapeHtml(customer.customerName)}</strong>
                </div>
                <div>
                    <span class="mini-label">Mobile Number</span>
                    <strong>${escapeHtml(customer.customerPhone)}</strong>
                </div>
            </div>
            <div class="detail-grid">
                <div><span>Email</span><strong>${escapeHtml(customer.customerEmail || 'No email')}</strong></div>
                <div><span>Alternate Phone</span><strong>${escapeHtml(customer.alternatePhone || 'Not set')}</strong></div>
                <div><span>Customer Type</span><strong>${escapeHtml(customer.customerType || 'Retail')}</strong></div>
                <div><span>Status</span><strong>${escapeHtml(customer.customerStatus || 'Active')}</strong></div>
                <div><span>City</span><strong>${escapeHtml(customer.city || 'Not set')}</strong></div>
                <div><span>Pincode</span><strong>${escapeHtml(customer.pincode || 'Not set')}</strong></div>
                <div><span>Source</span><strong>${escapeHtml(customer.customerSource || 'Manual Entry')}</strong></div>
                <div><span>Total Tickets</span><strong>${customer.totalTickets || 0}</strong></div>
            </div>
            <div class="profile-block">
                <span class="mini-label">Address</span>
                <p>${escapeHtml(customer.addressLine || 'Address not set')}</p>
            </div>
            <div class="profile-block">
                <span class="mini-label">Products Linked With This Name / Mobile</span>
                <p>${escapeHtml(productList.length ? productList.join(', ') : 'No linked products found')}</p>
                <div class="report-table-wrap mt-2">
                    <table class="table report-table">
                        <thead>
                            <tr>
                                <th>Product</th>
                                <th>Serial Number</th>
                                <th>Purchase Date</th>
                                <th>Warranty Until</th>
                                <th>Maintenance Due</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${products.length ? products.map(product => `
                                <tr>
                                    <td>${escapeHtml(product.productName || 'Unnamed product')}</td>
                                    <td>${escapeHtml(product.productSerialNumber || 'Not set')}</td>
                                    <td>${formatDate(product.purchaseDate)}</td>
                                    <td>${formatDate(product.warrantyValidUntil)}</td>
                                    <td>${formatDate(product.maintenanceDueDate)}</td>
                                </tr>
                            `).join('') : '<tr><td colspan="5">No linked products found.</td></tr>'}
                        </tbody>
                    </table>
                </div>
            </div>
            <div class="profile-block">
                <span class="mini-label">Notes</span>
                <p>${escapeHtml(customer.notes || 'No notes')}</p>
            </div>
        </div>
    `;
    ticketDetailsModal.show();
}

async function loadTechnicianMaster() {
    if (!currentUser || currentUser.role !== 'ADMIN') return;
    const params = new URLSearchParams();
    const search = valueOf('technicianSearchText').trim();
    if (search) params.set('search', search);
    technicianListCache = await fetchJson(`/api/admin/users/technician-master?${params}`);
    technicianPage = 0;
    renderTechnicianPage();
}

function handleTechnicianMasterSearch() {
    clearTimeout(technicianMasterSearchTimer);
    technicianMasterSearchTimer = setTimeout(loadTechnicianMaster, 250);
}

function renderTechnicianPage(page = technicianPage) {
    technicianPage = Math.max(page, 0);
    const start = technicianPage * rowsPerPage;
    const technicians = technicianListCache.slice(start, start + rowsPerPage);
    document.getElementById('technicianList').innerHTML = technicians.length ? technicians.map(technicianCard).join('') :
        '<div class="empty-state">No technician profile found for this search.</div>';
    renderClientPagination('technicianPagination', technicianListCache.length, technicianPage, renderTechnicianPage);
}

function technicianCard(user) {
    return `
        <article class="customer-card compact-customer-card">
            <div>
                <div class="ticket-title">
                    <strong>${escapeHtml(user.fullName)}</strong>
                    <span class="badge-status badge-good">${escapeHtml(user.technicianAvailabilityStatus || 'Available')}</span>
                </div>
                <p>${escapeHtml(user.mobileNumber || 'No mobile')} | ${escapeHtml(user.technicianSkillCategory || 'Skill not set')} | ${escapeHtml(user.technicianCity || 'City not set')}</p>
            </div>
            <div class="ticket-actions">
                <button class="btn btn-sm btn-soft-primary" type="button" onclick="showTechnicianDetails(${user.id})">Read More</button>
                <button class="btn btn-sm btn-soft-primary" type="button" onclick="editTechnician(${user.id})">Edit</button>
                <button class="btn btn-sm btn-soft-danger" type="button" onclick="deleteTechnician(${user.id}, this)">Delete</button>
            </div>
        </article>
    `;
}

async function saveTechnician(event) {
    event.preventDefault();
    if (!validateRequiredForm(event.target, 'Please fill technician name, mobile number and skill category.')) return;
    const id = valueOf('technicianId');
    const payload = technicianPayload();
    const button = event.submitter || event.target.querySelector('button[type="submit"]');
    await withButtonLoading(button, 'Saving...', async () => {
        const response = await fetch(id ? `/api/admin/users/technician-master/${id}` : '/api/admin/users', {
            method: id ? 'PUT' : 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to save technician. Username may already exist.'));
            return;
        }
        if (!id) {
            const body = await response.json();
            alert('Technician master record created. This is not application login access.');
        }
        resetTechnicianForm();
        await Promise.all([loadTechnicianMaster(), loadTechnicians(), loadUsersReport()]);
    });
}

function technicianPayload() {
    return {
        username: technicianUsernameValue(),
        password: '',
        fullName: valueOf('technicianFullName'),
        email: valueOf('technicianEmail'),
        mobileNumber: valueOf('technicianMobileNumber'),
        role: 'TECHNICIAN',
        active: false,
        menuAccess: '',
        technicianAddress: valueOf('technicianAddress'),
        technicianCity: valueOf('technicianCity'),
        technicianPincode: valueOf('technicianPincode'),
        technicianSkillCategory: valueOf('technicianSkillCategory'),
        technicianExperienceYears: valueOf('technicianExperienceYears') ? Number(valueOf('technicianExperienceYears')) : null,
        technicianIdProofType: valueOf('technicianIdProofType'),
        technicianIdProofNumber: valueOf('technicianIdProofNumber'),
        technicianJoiningDate: valueOf('technicianJoiningDate'),
        technicianAvailabilityStatus: valueOf('technicianAvailabilityStatus'),
        technicianNotes: valueOf('technicianNotesMaster')
    };
}

function technicianUsernameValue() {
    const existing = valueOf('technicianUsername');
    if (existing) return existing;
    const mobile = valueOf('technicianMobileNumber').replace(/\D/g, '');
    if (mobile) return `tech_${mobile}`;
    return `tech_${Date.now()}`;
}

function editTechnician(id) {
    const user = technicianListCache.find(item => Number(item.id) === Number(id));
    if (!user) return;
    document.getElementById('technicianId').value = user.id;
    document.getElementById('technicianFormTitle').textContent = `Edit technician #${user.id}`;
    document.getElementById('technicianFullName').value = user.fullName || '';
    document.getElementById('technicianUsername').value = user.username || '';
    document.getElementById('technicianEmail').value = user.email || '';
    document.getElementById('technicianMobileNumber').value = user.mobileNumber || '';
    document.getElementById('technicianAddress').value = user.technicianAddress || '';
    document.getElementById('technicianCity').value = user.technicianCity || '';
    document.getElementById('technicianPincode').value = user.technicianPincode || '';
    document.getElementById('technicianSkillCategory').value = user.technicianSkillCategory || '';
    document.getElementById('technicianExperienceYears').value = user.technicianExperienceYears ?? '';
    document.getElementById('technicianIdProofType').value = user.technicianIdProofType || '';
    document.getElementById('technicianIdProofNumber').value = user.technicianIdProofNumber || '';
    document.getElementById('technicianJoiningDate').value = user.technicianJoiningDate || '';
    document.getElementById('technicianAvailabilityStatus').value = user.technicianAvailabilityStatus || 'Available';
    document.getElementById('technicianNotesMaster').value = user.technicianNotes || '';
    window.scrollTo({ top: 0, behavior: 'smooth' });
}

function resetTechnicianForm() {
    document.getElementById('technicianForm').reset();
    document.getElementById('technicianId').value = '';
    document.getElementById('technicianFormTitle').textContent = 'Add technician';
    document.getElementById('technicianAvailabilityStatus').value = 'Available';
}

function showTechnicianDetails(id) {
    const user = technicianListCache.find(item => Number(item.id) === Number(id));
    if (!user) return;
    document.querySelector('#ticketDetailsModal .modal-title').textContent = 'Technician profile details';
    document.getElementById('ticketDetailsModalBody').innerHTML = `
        <div class="customer-profile-modal">
            <div class="profile-summary">
                <div>
                    <span class="mini-label">Technician Name</span>
                    <strong>${escapeHtml(user.fullName)}</strong>
                </div>
                <div>
                    <span class="mini-label">Mobile Number</span>
                    <strong>${escapeHtml(user.mobileNumber || 'No mobile')}</strong>
                </div>
            </div>
            <div class="detail-grid">
                <div><span>Email</span><strong>${escapeHtml(user.email || 'No email')}</strong></div>
                <div><span>Skill Category</span><strong>${escapeHtml(user.technicianSkillCategory || 'Not set')}</strong></div>
                <div><span>Experience</span><strong>${user.technicianExperienceYears ?? 0} year(s)</strong></div>
                <div><span>Availability</span><strong>${escapeHtml(user.technicianAvailabilityStatus || 'Available')}</strong></div>
                <div><span>ID Proof</span><strong>${escapeHtml(user.technicianIdProofType || 'Not set')}</strong></div>
                <div><span>ID Number</span><strong>${escapeHtml(user.technicianIdProofNumber || 'Not set')}</strong></div>
                <div><span>Joining Date</span><strong>${formatDate(user.technicianJoiningDate)}</strong></div>
                <div><span>City</span><strong>${escapeHtml(user.technicianCity || 'Not set')}</strong></div>
                <div><span>Pincode</span><strong>${escapeHtml(user.technicianPincode || 'Not set')}</strong></div>
            </div>
            <div class="profile-block">
                <span class="mini-label">Address</span>
                <p>${escapeHtml(user.technicianAddress || 'Address not set')}</p>
            </div>
            <div class="profile-block">
                <span class="mini-label">Notes</span>
                <p>${escapeHtml(user.technicianNotes || 'No notes')}</p>
            </div>
            <div class="ticket-actions">
                <button class="btn btn-sm btn-soft-primary" type="button" onclick="ticketDetailsModal.hide(); editTechnician(${user.id})">Edit</button>
                <button class="btn btn-sm btn-soft-danger" type="button" onclick="deleteTechnician(${user.id}, this)">Delete</button>
            </div>
        </div>
    `;
    ticketDetailsModal.show();
}

async function deleteTechnician(id, button) {
    if (!confirm('Delete this technician master record? If this technician is already used in tickets, make it inactive instead.')) return;
    await withButtonLoading(button, 'Deleting...', async () => {
        const response = await fetch(`/api/admin/users/technician-master/${id}`, { method: 'DELETE' });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to delete technician. This technician may already be linked to tickets.'));
            return;
        }
        ticketDetailsModal.hide();
        resetTechnicianForm();
        await Promise.all([loadTechnicianMaster(), loadTechnicians(), loadUsersReport()]);
    });
}

async function activateTechnician(id, button) {
    await withButtonLoading(button, 'Activating...', async () => {
        const response = await fetch(`/api/admin/users/${id}/activate`, { method: 'POST' });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to activate technician.'));
            return;
        }
        ticketDetailsModal.hide();
        await Promise.all([loadTechnicianMaster(), loadTechnicians(), loadUsersReport()]);
    });
}

async function deactivateTechnician(id, button) {
    if (!confirm('Make this technician inactive? They cannot login until admin activates them again.')) return;
    await withButtonLoading(button, 'Updating...', async () => {
        const response = await fetch(`/api/admin/users/${id}/deactivate`, { method: 'POST' });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to make technician inactive.'));
            return;
        }
        ticketDetailsModal.hide();
        await Promise.all([loadTechnicianMaster(), loadTechnicians(), loadUsersReport()]);
    });
}

async function resetTechnicianPassword(id, button) {
    if (!confirm('Reset this technician password and generate a new temporary password?')) return;
    await withButtonLoading(button, 'Resetting...', async () => {
        const response = await fetch(`/api/admin/users/${id}/reset-password`, { method: 'POST' });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to reset technician password.'));
            return;
        }
        const body = await response.json();
        alert(`Password reset done. Temporary password: ${body.temporaryPassword}`);
        ticketDetailsModal.hide();
        await Promise.all([loadTechnicianMaster(), loadUsersReport()]);
    });
}

function loadRoleMaster() {
    const roles = [
        ['ADMIN', 'Full access: users, masters, tickets, reports, graphical reports'],
        ['EMPLOYEE', 'Raise service tickets, upload sales product data, track customers'],
        ['TECHNICIAN', 'View assigned tracking work and close tickets with customer OTP']
    ];
    document.getElementById('roleMasterList').innerHTML = roles.map(([role, text]) => `
        <article class="role-card">
            <strong>${role}</strong>
            <p>${text}</p>
        </article>
    `).join('');
}

async function loadAdminRoleTemplates() {
    if (!currentUser || currentUser.role !== 'ADMIN') return;
    const list = document.getElementById('adminRoleTemplateList');
    if (!list) return;
    const roles = await fetchJson('/api/admin/users/role-templates');
    list.innerHTML = roles.length ? roles.map(role => `
        <article class="role-card">
            <strong>${escapeHtml(role.roleName)}</strong>
            <p>Base role: ${escapeHtml(role.baseRole)} | Status: ${role.active ? 'Active' : 'Inactive'}</p>
            <p>${escapeHtml(role.description || 'No description')}</p>
            <p>Menus: ${escapeHtml(role.menuAccess || 'No menus')}</p>
        </article>
    `).join('') : '<div class="empty-state">No admin-created roles yet.</div>';
}

async function createRoleTemplate(event) {
    event.preventDefault();
    if (!validateRequiredForm(event.target, 'Please enter role name before creating role.')) return;
    const payload = {
        roleName: valueOf('roleTemplateName'),
        baseRole: valueOf('roleTemplateBaseRole'),
        description: valueOf('roleTemplateDescription'),
        menuAccess: selectedRoleTemplateAccess()
    };
    const button = event.submitter || event.target.querySelector('button[type="submit"]');
    await withButtonLoading(button, 'Creating...', async () => {
        const response = await fetch('/api/admin/users/role-templates', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to create role.'));
            return;
        }
        document.getElementById('roleTemplateForm').reset();
        applyDefaultRoleTemplateAccess();
        await loadAdminRoleTemplates();
    });
}

function selectedRoleTemplateAccess() {
    return Array.from(document.querySelectorAll('.roleTemplateAccessInput:checked'))
        .map(input => input.value)
        .join(',');
}

function applyDefaultRoleTemplateAccess() {
    const allowed = defaultMenusForRole(valueOf('roleTemplateBaseRole')).split(',');
    document.querySelectorAll('.roleTemplateAccessInput').forEach(input => {
        input.checked = allowed.includes(input.value);
    });
}

function productCard(product) {
    return `
        <article class="product-card">
            <div>
                <strong>${escapeHtml(product.customerName)}</strong>
                <p>${escapeHtml(product.productName)} | ${escapeHtml(product.productSerialNumber || 'No serial')} | ${escapeHtml(product.customerPhone)}</p>
                <p class="ticket-detail">Warranty until: ${product.warrantyValidUntil || 'Not set'} | Maintenance due: ${product.maintenanceDueDate || 'Not set'} | Ref: ${escapeHtml(product.salesTeamReference || 'None')}</p>
            </div>
            <button class="btn btn-sm btn-soft-primary" onclick='fillMaintenanceTicket(${JSON.stringify(product)})'>Raise Maintenance</button>
        </article>
    `;
}

function fillMaintenanceTicket(product) {
    // When employee clicks "Raise Maintenance", copy product data into ticket form.
    document.getElementById('ticketId').value = '';
    document.getElementById('ticketFormTitle').textContent = 'Raise maintenance ticket';
    document.getElementById('editRemarksBox').classList.add('d-none');
    document.getElementById('editRemarks').required = false;
    document.getElementById('editRemarks').value = '';
    document.getElementById('customerName').value = product.customerName || '';
    document.getElementById('customerPhone').value = product.customerPhone || '';
    document.getElementById('customerEmail').value = product.customerEmail || '';
    document.getElementById('customerAddress').value = '';
    document.getElementById('productName').value = product.productName || '';
    document.getElementById('productSerialNumber').value = product.productSerialNumber || '';
    document.getElementById('serviceCategory').value = 'MAINTENANCE';
    document.getElementById('maintenancePlanName').value = product.salesTeamReference || 'Maintenance follow-up';
    document.getElementById('maintenanceDueDate').value = product.maintenanceDueDate || '';
    document.getElementById('issueType').value = 'Other';
    document.getElementById('priority').value = 'Medium';
    document.getElementById('complaintDetails').value = 'Maintenance follow-up raised from uploaded sales product data.';
    loadProductsForTicketCustomer(product.customerPhone);
    toggleServiceCategoryPanels();
    window.scrollTo({ top: 0, behavior: 'smooth' });
}

async function uploadProducts(event) {
    event.preventDefault();
    // FormData is required for file upload. JSON cannot directly send a file.
    const fileInput = document.getElementById('productCsv');
    const formData = new FormData();
    formData.append('file', fileInput.files[0]);
    const button = event.submitter || event.target.querySelector('button[type="submit"]');
    await withButtonLoading(button, 'Uploading...', async () => {
        const response = await fetch('/api/products/upload', {
            method: 'POST',
            body: formData
        });
        if (!response.ok) {
            alert(await errorMessage(response, 'Could not upload products. Please check the CSV format and date values.'));
            return;
        }
        fileInput.value = '';
        await loadProducts();
    });
}

async function saveTicket(event) {
    event.preventDefault();
    if (!validateRequiredForm(event.target, 'Please fill all mandatory fields marked with * before saving ticket.')) return;
    if (isTicketSaving) return;
    isTicketSaving = true;
    const saveButton = event.submitter || event.target.querySelector('button[type="submit"]');
    const finishLoading = setButtonLoading(saveButton, 'Saving...');
    const id = valueOf('ticketId');
    if (id && !valueOf('editRemarks').trim()) {
        alert('Edit remarks are mandatory. Please explain why this ticket is being modified.');
        document.getElementById('editRemarks').focus();
        isTicketSaving = false;
        finishLoading();
        return;
    }
    // Convert form fields into a JSON object that matches ServiceTicketRequest.java.
    const payload = Object.fromEntries(ticketFields.map(field => [field, normalizeTicketValue(field, valueOf(field))]));
    try {
        const response = await fetch(id ? `/api/tickets/${id}` : '/api/tickets', {
            method: id ? 'PUT' : 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to save ticket. Please check the required fields.'));
            return;
        }
        resetTicketForm();
        await Promise.all([loadStats(), loadTickets(), loadCustomers(), loadProducts(), loadTicketReport(), loadAllTicketReport()]);
    } catch (error) {
        alert(error.message || 'Unable to save ticket. Please check the entered details and try again.');
    } finally {
        isTicketSaving = false;
        finishLoading();
    }
}

async function saveCustomer(event) {
    event.preventDefault();
    if (!validateRequiredForm(event.target, 'Please fill all mandatory fields marked with * before saving customer.')) return;
    const id = valueOf('cmsCustomerId');
    const payload = customerPayload();
    const button = event.submitter || event.target.querySelector('button[type="submit"]');
    await withButtonLoading(button, 'Saving...', async () => {
        const response = await fetch(id ? `/api/customers/${id}` : '/api/customers', {
            method: id ? 'PUT' : 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to save customer. Mobile number may already exist.'));
            return;
        }
        resetCustomerForm();
        await loadCustomers();
    });
}

function customerPayload() {
    return {
        customerName: valueOf('cmsCustomerName'),
        customerPhone: valueOf('cmsCustomerPhone'),
        customerEmail: valueOf('cmsCustomerEmail'),
        alternatePhone: valueOf('cmsAlternatePhone'),
        addressLine: valueOf('cmsAddressLine'),
        city: valueOf('cmsCity'),
        pincode: valueOf('cmsPincode'),
        customerType: valueOf('cmsCustomerType'),
        customerSource: valueOf('cmsCustomerSource'),
        customerStatus: valueOf('cmsCustomerStatus'),
        latestProductName: valueOf('cmsLatestProductName'),
        latestProductSerialNumber: valueOf('cmsLatestProductSerialNumber'),
        notes: valueOf('cmsNotes')
    };
}

function editCustomer(customer) {
    document.getElementById('cmsCustomerId').value = customer.id;
    document.getElementById('customerFormTitle').textContent = `Edit customer #${customer.id}`;
    document.getElementById('cmsCustomerName').value = customer.customerName || '';
    document.getElementById('cmsCustomerPhone').value = customer.customerPhone || '';
    document.getElementById('cmsCustomerEmail').value = customer.customerEmail || '';
    document.getElementById('cmsAlternatePhone').value = customer.alternatePhone || '';
    document.getElementById('cmsAddressLine').value = customer.addressLine || '';
    document.getElementById('cmsCity').value = customer.city || '';
    document.getElementById('cmsPincode').value = customer.pincode || '';
    document.getElementById('cmsCustomerType').value = customer.customerType || 'Retail';
    document.getElementById('cmsCustomerSource').value = customer.customerSource || 'Manual Entry';
    document.getElementById('cmsCustomerStatus').value = customer.customerStatus || 'Active';
    document.getElementById('cmsLatestProductName').value = customer.latestProductName || '';
    document.getElementById('cmsLatestProductSerialNumber').value = customer.latestProductSerialNumber || '';
    document.getElementById('cmsNotes').value = customer.notes || '';
    window.scrollTo({ top: 0, behavior: 'smooth' });
}

function resetCustomerForm() {
    document.getElementById('customerForm').reset();
    document.getElementById('cmsCustomerId').value = '';
    document.getElementById('customerFormTitle').textContent = 'Add customer';
}

function raiseTicketFromCustomer(customer) {
    showMenu('TICKETS');
    document.getElementById('customerName').value = customer.customerName || '';
    document.getElementById('customerPhone').value = customer.customerPhone || '';
    document.getElementById('customerEmail').value = customer.customerEmail || '';
    document.getElementById('customerAddress').value = customer.addressLine || '';
    document.getElementById('productName').value = '';
    document.getElementById('productSerialNumber').value = '';
    selectedTicketCustomerPhone = customer.customerPhone || '';
    customerProductCache = [];
    fillProductSuggestionList([]);
    document.getElementById('complaintDetails').value = `Service request raised from CMS customer profile. Notes: ${customer.notes || 'None'}`;
    window.scrollTo({ top: 0, behavior: 'smooth' });
}

async function deleteCustomer(id, button) {
    if (!confirm('Delete this customer profile?')) return;
    await withButtonLoading(button, 'Deleting...', async () => {
        await fetch(`/api/customers/${id}`, { method: 'DELETE' });
        await loadCustomers();
    });
}

function editTicket(ticket) {
    // Fill the form with an existing ticket so admin/employee can update it.
    document.getElementById('ticketId').value = ticket.id;
    document.getElementById('ticketFormTitle').textContent = `Edit ticket ${ticket.serviceNumber || `#${ticket.id}`}`;
    document.getElementById('editRemarksBox').classList.remove('d-none');
    document.getElementById('editRemarks').required = true;
    document.getElementById('editRemarks').value = '';
    ticketFields.forEach(field => {
        const input = document.getElementById(field);
        if (!input) return;
        if (field === 'assignedTechnicianId') {
            input.value = ticket.assignedTechnician?.id || '';
        } else {
            input.value = ticket[field] ?? '';
        }
    });
    toggleServiceCategoryPanels();
    loadProductsForTicketCustomer(ticket.customerPhone);
    window.scrollTo({ top: 0, behavior: 'smooth' });
}

async function startTicket(id, button) {
    // Technician changes ticket status from ASSIGNED to IN_PROGRESS.
    await withButtonLoading(button, 'Starting...', async () => {
        const response = await fetch(`/api/tickets/${id}/start`, { method: 'POST' });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to start ticket.'));
            return;
        }
        await Promise.all([loadStats(), loadTickets(), loadTicketReport(), loadAllTicketReport()]);
    });
}

function showCloseTicket(id) {
    // Open Bootstrap modal where technician enters customer OTP and closure notes.
    document.getElementById('closeTicketId').value = id;
    document.getElementById('closeForm').reset();
    document.getElementById('closeTicketId').value = id;
    closeModal.show();
}

async function closeTicket(event) {
    event.preventDefault();
    if (!validateRequiredForm(event.target, 'Please fill all mandatory fields marked with * before resolving ticket.')) return;
    const id = valueOf('closeTicketId');
    const button = event.submitter || event.target.querySelector('button[type="submit"]');
    await withButtonLoading(button, 'Resolving...', async () => {
        // Backend will reject this request if closureOtp does not match.
        const response = await fetch(`/api/tickets/${id}/close`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                technicianNotes: valueOf('technicianNotes'),
                closureSummary: valueOf('closureSummary'),
                closureOtp: valueOf('closureOtp')
            })
        });
        if (!response.ok) {
            const message = await errorMessage(response, 'Unable to resolve ticket. Please verify the customer OTP.');
            alert(message.includes('Enter correct OTP') ? 'Enter correct OTP' : message);
            return;
        }
        closeModal.hide();
        await Promise.all([loadStats(), loadTickets(), loadTicketReport(), loadAllTicketReport()]);
    });
}

function showReopenTicket(id) {
    document.getElementById('reopenForm').reset();
    document.getElementById('reopenTicketId').value = id;
    reopenModal.show();
}

async function reopenTicket(event) {
    event.preventDefault();
    if (!validateRequiredForm(event.target, 'Please enter the reopen reason before reopening ticket.')) return;
    const id = valueOf('reopenTicketId');
    const button = event.submitter || event.target.querySelector('button[type="submit"]');
    await withButtonLoading(button, 'Reopening...', async () => {
        const response = await fetch(`/api/tickets/${id}/reopen`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                reopenReason: valueOf('reopenReason'),
                assignedTechnicianId: valueOf('reopenTechnicianId') ? Number(valueOf('reopenTechnicianId')) : null,
                nextExpectedVisitDate: valueOf('reopenNextExpectedVisitDate') || null
            })
        });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to reopen ticket.'));
            return;
        }
        reopenModal.hide();
        await Promise.all([loadStats(), loadTickets(), loadTicketReport(), loadAllTicketReport()]);
    });
}

async function showFollowUp(ticket) {
    document.getElementById('followUpForm').reset();
    document.getElementById('followUpTicketId').value = ticket.id;
    document.getElementById('followUpContext').innerHTML = `
        <strong>${escapeHtml(ticket.serviceNumber || `#${ticket.id}`)}</strong>
        <span>${escapeHtml(ticket.customerName)} | ${escapeHtml(ticket.productName)} | Current technician: ${escapeHtml(ticket.assignedTechnician?.fullName || 'Not assigned')}</span>
        <span>Expected visit: ${ticket.expectedVisitDate || 'Pending'} | Existing follow-ups: ${ticket.followUpCount || 0}</span>
    `;
    await loadFollowUpHistory(ticket.id);
    followUpModal.show();
}

async function loadFollowUpHistory(ticketId) {
    const history = await fetchJson(`/api/tickets/${ticketId}/follow-ups`);
    const box = document.getElementById('followUpHistory');
    if (!history.length) {
        box.innerHTML = '<div class="empty-state">No follow-ups recorded yet.</div>';
        return;
    }
    box.innerHTML = `
        <div class="mini-label">Visit / Follow-up History</div>
        ${history.map(item => `
            <article class="followup-row">
                <strong>Visit Log ${item.followUpNumber} | ${formatDate(item.createdAt)}</strong>
                <p>${escapeHtml(item.reason)} | Visited: ${item.technicianVisited ? 'Yes' : 'No'} | Resolved: ${item.resolvedAfterFollowUp ? 'Yes' : 'No'}</p>
                <p>Old technician: ${escapeHtml(item.previousTechnician?.fullName || 'Not assigned')} | New technician: ${escapeHtml(item.newTechnician?.fullName || 'No change')}</p>
                <p><strong>Problem observed:</strong> ${escapeHtml(item.visitIssueObserved || 'Not recorded')}</p>
                <p><strong>Technician update:</strong> ${escapeHtml(item.technicianUpdate || 'Not recorded')}</p>
                <p><strong>Action taken / next plan:</strong> ${escapeHtml(item.actionTaken || 'Not recorded')}</p>
                <p>${escapeHtml(item.notes || 'No notes')}</p>
            </article>
        `).join('')}
    `;
}

async function saveFollowUp(event) {
    event.preventDefault();
    if (!validateRequiredForm(event.target, 'Please select visit result and enter technician update before saving.')) return;
    const id = valueOf('followUpTicketId');
    const visit = visitLogPayload();
    const button = event.submitter || event.target.querySelector('button[type="submit"]');
    await withButtonLoading(button, 'Saving...', async () => {
        const response = await fetch(`/api/tickets/${id}/follow-ups`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                reason: visit.reason,
                notes: visit.notes,
                visitIssueObserved: visit.visitIssueObserved,
                technicianUpdate: visit.technicianUpdate,
                actionTaken: visit.actionTaken,
                technicianVisited: visit.technicianVisited,
                resolvedAfterFollowUp: visit.resolvedAfterFollowUp,
                newTechnicianId: valueOf('followUpTechnicianId') ? Number(valueOf('followUpTechnicianId')) : null,
                nextExpectedVisitDate: valueOf('followUpNextVisitDate') || null
            })
        });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to save follow-up.'));
            return;
        }
        followUpModal.hide();
        await Promise.all([loadStats(), loadTickets(), loadTicketReport(), loadAllTicketReport()]);
    });
}

function visitLogPayload() {
    const result = valueOf('visitResult');
    const update = valueOf('simpleVisitUpdate');
    const reasonMap = {
        VISITED_NOT_RESOLVED: 'Technician visited but issue not resolved',
        NOT_VISITED: 'Technician did not visit on expected date',
        CUSTOMER_RESCHEDULED: 'Customer requested reschedule',
        NEED_NEW_TECHNICIAN: 'Need to assign new technician',
        VISITED_RESOLVED: 'Technician visited and issue resolved'
    };
    const technicianVisited = result === 'VISITED_NOT_RESOLVED' || result === 'VISITED_RESOLVED';
    const resolvedAfterFollowUp = result === 'VISITED_RESOLVED';
    return {
        reason: reasonMap[result] || 'Technician update',
        notes: update,
        visitIssueObserved: update,
        technicianUpdate: update,
        actionTaken: update,
        technicianVisited,
        resolvedAfterFollowUp
    };
}

async function deleteTicket(id, button) {
    if (!confirm('Delete this service ticket?')) return;
    await withButtonLoading(button, 'Deleting...', async () => {
        const response = await fetch(`/api/tickets/${id}`, { method: 'DELETE' });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to delete ticket.'));
            return;
        }
        await Promise.all([loadStats(), loadTickets(), loadTicketReport(), loadAllTicketReport()]);
    });
}

function resetTicketForm() {
    document.getElementById('ticketForm').reset();
    document.getElementById('ticketId').value = '';
    document.getElementById('ticketFormTitle').textContent = 'Raise service ticket';
    document.getElementById('editRemarksBox').classList.add('d-none');
    document.getElementById('editRemarks').required = false;
    document.getElementById('editRemarks').value = '';
    customerProductCache = [];
    fillProductSuggestionList([]);
    setDefaults();
}

function toggleServiceCategoryPanels() {
    const category = valueOf('serviceCategory');
    document.getElementById('warrantyFields').classList.toggle('d-none', category !== 'WARRANTY');
    document.getElementById('maintenanceFields').classList.toggle('d-none', category !== 'MAINTENANCE');
}

async function createUser(event) {
    event.preventDefault();
    if (!validateRequiredForm(event.target, 'Please fill all mandatory fields marked with * before creating user.')) return;
    // Admin user creation form. Role selected here controls user privilege.
    const payload = {
        fullName: valueOf('newFullName'),
        username: valueOf('newUsername'),
        email: valueOf('newEmail'),
        mobileNumber: valueOf('newMobileNumber'),
        // Backend generates the temporary password and returns it once.
        password: '',
        role: valueOf('newRole'),
        menuAccess: selectedMenuAccess()
    };
    const button = event.submitter || event.target.querySelector('button[type="submit"]');
    await withButtonLoading(button, 'Creating...', async () => {
        const response = await fetch('/api/admin/users', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to create user. Username may already exist.'));
            return;
        }
        const body = await response.json();
        document.getElementById('userForm').reset();
        applyDefaultMenuAccessForRole();
        alert(`User created. Temporary password: ${body.temporaryPassword}. User must change it at first login.`);
        await Promise.all([loadUsers(), loadTechnicians()]);
    });
}

async function loadUsers() {
    if (!currentUser || currentUser.role !== 'ADMIN') return;
    const users = await fetchJson('/api/admin/users');
    document.getElementById('accessUserList').innerHTML = '<div class="empty-state">Enter a username and select one user to modify menu access.</div>';
    document.getElementById('statusUserList').innerHTML = '<div class="empty-state">Enter a username and select one user to activate, inactive, or reset password.</div>';
    renderUsersReport(users);
}

async function searchUsernames(inputId, datalistId) {
    // Admin types username; backend returns matching usernames for dropdown.
    const searchText = valueOf(inputId).trim();
    if (searchText.length < 2) {
        document.getElementById(datalistId).innerHTML = '';
        return;
    }
    const users = await fetchJson(`/api/admin/users/search?username=${encodeURIComponent(searchText)}`);
    document.getElementById(datalistId).innerHTML = users.map(user => `
        <option value="${escapeHtml(user.username)}">${escapeHtml(user.fullName)} | ${escapeHtml(user.role)}</option>
    `).join('');
}

async function loadSelectedUserForAccess(username) {
    const user = await fetchJson(`/api/admin/users/by-username?username=${encodeURIComponent(username)}`);
    document.getElementById('accessUserList').innerHTML = userAccessCard(user);
}

async function loadSelectedUserForStatus(username) {
    const user = await fetchJson(`/api/admin/users/by-username?username=${encodeURIComponent(username)}`);
    document.getElementById('statusUserList').innerHTML = userStatusCard(user);
}

function userAccessCard(user) {
    return `
        <div class="user-row">
            <div class="user-row-head">
                <strong>${escapeHtml(user.fullName)}</strong>
                ${user.active ? '<span class="badge-status badge-good">Active</span>' : '<span class="badge-status badge-bad">Inactive</span>'}
            </div>
            <div class="text-secondary small">${escapeHtml(user.username)} | ${escapeHtml(user.email || 'No email')} | ${escapeHtml(user.mobileNumber || 'No mobile')} | ${user.role}</div>
            <div class="text-secondary small">Wrong attempts: ${user.failedLoginAttempts || 0} | Password change: ${user.passwordChangeRequired ? 'Required' : 'Done'}</div>
            <div class="inline-access-box">
                <div class="inline-access-header">
                    <span class="mini-label">Edit menu access</span>
                    <select class="form-select form-select-sm userRoleInput" data-user-id="${user.id}">
                        ${['ADMIN', 'EMPLOYEE', 'TECHNICIAN'].map(role =>
                            `<option value="${role}" ${role === user.role ? 'selected' : ''}>${role}</option>`
                        ).join('')}
                    </select>
                </div>
                <div class="inline-access-grid">
                    ${menuAccessCheckboxes(user)}
                </div>
            </div>
            <div class="user-actions">
                <button class="btn btn-sm btn-primary" onclick="saveUserAccess(${user.id})">Save Access</button>
            </div>
        </div>
    `;
}

function userStatusCard(user) {
    return `
        <div class="user-row">
            <div class="user-row-head">
                <strong>${escapeHtml(user.fullName)}</strong>
                ${user.active ? '<span class="badge-status badge-good">Active</span>' : '<span class="badge-status badge-bad">Inactive</span>'}
            </div>
            <div class="text-secondary small">${escapeHtml(user.username)} | ${escapeHtml(user.email || 'No email')} | ${escapeHtml(user.mobileNumber || 'No mobile')} | ${user.role}</div>
            <div class="text-secondary small">Wrong attempts: ${user.failedLoginAttempts || 0} | Password change: ${user.passwordChangeRequired ? 'Required' : 'Done'}</div>
            <div class="user-actions">
                ${user.active ? `<button class="btn btn-sm btn-soft-danger" onclick="deactivateUser(${user.id}, this)">Make Inactive</button>` : `<button class="btn btn-sm btn-soft-primary" onclick="activateUser(${user.id}, this)">Make Active</button>`}
                <button class="btn btn-sm btn-soft-danger" onclick="resetUserPassword(${user.id}, this)">Reset Password</button>
            </div>
        </div>
    `;
}

function menuAccessCheckboxes(user) {
    const access = (user.menuAccess || defaultMenusForRole(user.role)).split(',').map(item => item.trim());
    return menuOptions.map(([value, label]) => `
        <label>
            <input type="checkbox" class="userAccessInput" data-user-id="${user.id}" value="${value}" ${access.includes(value) ? 'checked' : ''}>
            ${label}
        </label>
    `).join('');
}

async function saveUserAccess(id) {
    const role = document.querySelector(`.userRoleInput[data-user-id="${id}"]`).value;
    const menuAccess = Array.from(document.querySelectorAll(`.userAccessInput[data-user-id="${id}"]:checked`))
        .map(input => input.value)
        .join(',');
    const button = document.querySelector(`button[onclick="saveUserAccess(${id})"]`);
    await withButtonLoading(button, 'Saving...', async () => {
        const response = await fetch(`/api/admin/users/${id}/access`, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ role, menuAccess })
        });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to update menu access.'));
            return;
        }
        alert('Menu access updated.');
        await Promise.all([loadSelectedUserForAccess(valueOf('accessUsernameSearch')), loadUsersReport(), loadTechnicians()]);
    });
}

function renderUsersReport(users) {
    const body = document.getElementById('usersReportBody');
    if (!body) return;
    usersReportCache = users || [];
    usersReportPage = Math.min(usersReportPage, Math.max(Math.ceil(usersReportCache.length / rowsPerPage) - 1, 0));
    const start = usersReportPage * rowsPerPage;
    const pageUsers = usersReportCache.slice(start, start + rowsPerPage);
    body.innerHTML = pageUsers.map(user => `
        <tr>
            <td><strong>${escapeHtml(user.fullName)}</strong><div class="text-secondary small">${escapeHtml(user.username)} | ${escapeHtml(user.email || 'No email')} | ${escapeHtml(user.mobileNumber || 'No mobile')}</div></td>
            <td>${user.role}</td>
            <td>${user.active ? '<span class="badge-status badge-good">Active</span>' : '<span class="badge-status badge-bad">Inactive</span>'}</td>
            <td>${user.passwordChangeRequired ? 'Change required' : 'Updated'}<div class="text-secondary small">Wrong attempts: ${user.failedLoginAttempts || 0}</div></td>
            <td>${escapeHtml(user.menuAccess || defaultMenusForRole(user.role))}</td>
        </tr>
    `).join('');
    renderClientPagination('usersReportPagination', usersReportCache.length, usersReportPage, showUsersReportPage);
}

function showUsersReportPage(page) {
    usersReportPage = Math.max(page, 0);
    renderUsersReport(usersReportCache);
}

async function loadUsersReport() {
    const users = await fetchJson('/api/admin/users');
    renderUsersReport(users);
}

async function activateUser(id, button) {
    // Admin action: unlock an inactive account and clear wrong password attempts.
    await withButtonLoading(button, 'Activating...', async () => {
        const response = await fetch(`/api/admin/users/${id}/activate`, { method: 'POST' });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to activate user.'));
            return;
        }
        await Promise.all([loadSelectedUserForStatus(valueOf('statusUsernameSearch')), loadUsersReport()]);
    });
}

async function deactivateUser(id, button) {
    // Admin action: manually make a user inactive so they cannot login.
    if (!confirm('Make this user inactive? They cannot login until admin activates them again.')) return;
    await withButtonLoading(button, 'Updating...', async () => {
        const response = await fetch(`/api/admin/users/${id}/deactivate`, { method: 'POST' });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to make user inactive.'));
            return;
        }
        await Promise.all([loadSelectedUserForStatus(valueOf('statusUsernameSearch')), loadUsersReport()]);
    });
}

async function resetUserPassword(id, button) {
    // Admin action: generate a new temporary password and force next-login password change.
    if (!confirm('Reset this user password and generate a new temporary password?')) return;
    await withButtonLoading(button, 'Resetting...', async () => {
        const response = await fetch(`/api/admin/users/${id}/reset-password`, { method: 'POST' });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to reset password.'));
            return;
        }
        const body = await response.json();
        alert(`Password reset done. Temporary password: ${body.temporaryPassword}`);
        await Promise.all([loadSelectedUserForStatus(valueOf('statusUsernameSearch')), loadUsersReport()]);
    });
}

function applyMenuAccess() {
    const allowed = allowedMenus();
    document.querySelectorAll('[data-target-menu]').forEach(button => {
        const menu = button.dataset.targetMenu;
        const adminOnlyDenied = menu === 'ADD_TECHNICIANS' && currentUser.role !== 'ADMIN';
        button.classList.toggle('d-none', adminOnlyDenied || (menu === 'REPORTS' ? !hasReportsAccess() : !allowed.includes(menu)));
    });
    document.querySelectorAll('[data-menu-section]').forEach(section => {
        const menu = section.dataset.menuSection;
        section.classList.toggle('menu-denied', !sectionAllowed(menu, allowed));
    });
    applyReportAccess();
    applyUserSectionAccess();
}

function showMenu(menu) {
    if (menu === 'ADD_TECHNICIANS' && currentUser.role !== 'ADMIN') {
        menu = firstAllowedMenu();
    }
    if (!allowedMenus().includes(menu)) {
        menu = firstAllowedMenu();
    }
    const visibleSection = menu === 'CLOSE_TICKET' ? 'TRACKING' : menu;
    document.querySelectorAll('[data-menu-section]').forEach(section => {
        const isVisible = section.dataset.menuSection === visibleSection;
        section.classList.toggle('d-none', !isVisible);
        section.hidden = !isVisible;
    });
    document.querySelectorAll('[data-target-menu]').forEach(button => {
        const isActive = button.dataset.targetMenu === menu;
        button.classList.toggle('active', isActive);
    });
    updateTrackingMenuTitle(menu);
}

function updateTrackingMenuTitle(menu) {
    const eyebrow = document.getElementById('trackingEyebrow');
    const title = document.getElementById('trackingTitle');
    if (!eyebrow || !title) return;
    if (menu === 'CLOSE_TICKET') {
        eyebrow.textContent = 'Close Ticket';
        title.textContent = 'Start, log visits, resolve, or reopen tickets';
    } else {
        eyebrow.textContent = 'Tracking';
        title.textContent = 'Service ticket tracking';
    }
}

function allowedMenus() {
    const access = currentUser?.menuAccess || defaultMenusForRole(currentUser?.role);
    const menus = access.split(',').map(menu => menu.trim()).filter(Boolean);
    // Older users may still have MASTERS in the database.
    // This converts that old single menu into the new separate screens.
    if (menus.includes('MASTERS')) {
        if (currentUser?.role === 'ADMIN') {
            menus.push('USER_MANAGEMENT', 'PRODUCT_UPLOAD', 'ROLE_MASTER');
        } else if (currentUser?.role === 'EMPLOYEE') {
            menus.push('PRODUCT_UPLOAD');
        }
    }
    if (menus.some(menu => reportMenuKeys().includes(menu)) && !menus.includes('REPORTS')) {
        menus.push('REPORTS');
    }
    if ((currentUser?.role === 'ADMIN' || currentUser?.role === 'EMPLOYEE') && !menus.includes('CLOSE_TICKET')) {
        menus.push('CLOSE_TICKET');
    }
    // The Close Ticket menu is shared by admin, employee, and technician.
    // Admin/employee can close any started ticket; technicians can close only assigned tickets.
    return [...new Set(menus.filter(menu => menu !== 'MASTERS'))];
}

function firstAllowedMenu() {
    return allowedMenus()[0] || 'DASHBOARD';
}

function defaultMenusForRole(role) {
    if (role === 'TECHNICIAN') return 'DASHBOARD,CLOSE_TICKET,TRACKING';
    if (role === 'ADMIN') return 'DASHBOARD,TICKETS,CLOSE_TICKET,USER_MANAGEMENT,REPORTS,REPORT_ALL_TICKETS,REPORT_CATEGORY,PRODUCT_UPLOAD,ROLE_MASTER,CUSTOMERS,ADD_TECHNICIANS,EDIT_HISTORY';
    return 'DASHBOARD,TICKETS,CLOSE_TICKET,REPORTS,REPORT_ALL_TICKETS,REPORT_CATEGORY,PRODUCT_UPLOAD,CUSTOMERS';
}

function hasMenuAccess(menu) {
    return allowedMenus().includes(menu);
}

function sectionAllowed(menu, allowed) {
    // Close Ticket and Tracking use the same ticket-list section in the page.
    // So a user with CLOSE_TICKET must be allowed to see the TRACKING section also.
    if (menu === 'REPORTS') return hasReportsAccess();
    if (menu === 'TRACKING') return allowed.includes('TRACKING') || allowed.includes('CLOSE_TICKET');
    return allowed.includes(menu);
}

function selectedMenuAccess() {
    return Array.from(document.querySelectorAll('.menuAccessInput:checked')).map(input => input.value).join(',');
}

function applyDefaultMenuAccessForRole() {
    const allowed = defaultMenusForRole(valueOf('newRole')).split(',');
    document.querySelectorAll('.menuAccessInput').forEach(input => {
        input.checked = allowed.includes(input.value);
    });
}

function renderReports() {
    if (!currentStats) return;
    document.getElementById('reportSummary').innerHTML = `
        <div class="report-card"><span>Total active tickets</span><strong>${currentStats.activeTickets}</strong></div>
        <div class="report-card"><span>Tickets created today</span><strong>${currentStats.createdToday}</strong></div>
        <div class="report-card"><span>Resolved tickets</span><strong>${currentStats.closedTickets}</strong></div>
        <div class="report-card"><span>Pending action</span><strong>${currentStats.newTickets + currentStats.assignedTickets}</strong></div>
    `;
}

async function loadTicketReport(page = ticketReportPage) {
    if (!document.getElementById('ticketReportBody')) return;
    ticketReportPage = Math.max(page, 0);
    const params = new URLSearchParams();
    addParam(params, 'serviceCategory', valueOf('reportServiceCategory'));
    addParam(params, 'fromDate', valueOf('reportFromDate'));
    addParam(params, 'toDate', valueOf('reportToDate'));
    params.set('page', ticketReportPage);
    try {
        const report = await fetchJson(`/api/tickets/report?${params}`);
        renderTicketReportRows(report.content || []);
        renderTicketReportPagination(report);
    } catch (error) {
        document.getElementById('ticketReportBody').innerHTML =
            '<tr><td colspan="9" class="text-center text-danger">Unable to load report. Please check the filters and login session.</td></tr>';
        document.getElementById('ticketReportPagination').innerHTML = '';
    }
}

async function loadAllTicketReport(page = allTicketReportPage) {
    if (!document.getElementById('allTicketReportBody')) return;
    allTicketReportPage = Math.max(page, 0);
    const params = new URLSearchParams();
    addParam(params, 'fromDate', valueOf('allReportFromDate'));
    addParam(params, 'toDate', valueOf('allReportToDate'));
    params.set('page', allTicketReportPage);
    try {
        const report = await fetchJson(`/api/tickets/report?${params}`);
        renderReportRows('allTicketReportBody', report.content || []);
        renderReportPagination('allTicketReportPagination', report, loadAllTicketReport);
    } catch (error) {
        document.getElementById('allTicketReportBody').innerHTML =
            '<tr><td colspan="9" class="text-center text-danger">Unable to load report. Please check the filters and login session.</td></tr>';
        document.getElementById('allTicketReportPagination').innerHTML = '';
    }
}

async function refreshTicketReport() {
    ticketReportPage = 0;
    await loadTicketReport(0);
}

async function refreshAllTicketReport() {
    allTicketReportPage = 0;
    await loadAllTicketReport(0);
}

function renderTicketReportRows(tickets) {
    renderReportRows('ticketReportBody', tickets);
}

function renderReportRows(bodyId, tickets) {
    const body = document.getElementById(bodyId);
    if (!tickets.length) {
        body.innerHTML = '<tr><td colspan="9" class="text-center text-secondary">No tickets found for this report filter.</td></tr>';
        return;
    }
    const canModifyTickets = currentUser.role === 'ADMIN' || currentUser.role === 'EMPLOYEE';
    const canStartTicket = currentUser.role === 'ADMIN' || currentUser.role === 'EMPLOYEE';
    const canCloseTicket = currentUser.role === 'ADMIN' || currentUser.role === 'EMPLOYEE';
    body.innerHTML = tickets.map(ticket => `
        <tr>
            <td><strong>${escapeHtml(ticket.serviceNumber || `#${ticket.id}`)}</strong></td>
            <td>${formatDate(ticket.createdAt)}</td>
            <td>${serviceBadge(ticket.serviceCategory)}</td>
            <td>${escapeHtml(ticket.customerName)}<div class="text-secondary small">${escapeHtml(ticket.customerPhone)}</div></td>
            <td>${escapeHtml(ticket.productName)}<div class="text-secondary small">${escapeHtml(ticket.productSerialNumber || 'No serial')}</div></td>
            <td>${badge(ticket.status)}<div class="text-secondary small">Visit logs: ${ticket.followUpCount || 0}</div>${isResolvedStatus(ticket.status) ? `<div class="text-secondary small">Final update by: ${escapeHtml(ticket.closedByUsername || ticket.closedBy?.username || 'Not recorded')} (${escapeHtml(ticket.closedByRole || ticket.closedBy?.role || 'Role not recorded')})</div>` : ''}</td>
            <td>${escapeHtml(ticket.raisedBy?.fullName || ticket.raisedBy?.username || 'Not recorded')}<div class="text-secondary small">${escapeHtml(ticket.raisedBy?.mobileNumber || ticket.raisedBy?.email || 'Contact not recorded')}</div></td>
            <td>${escapeHtml(ticket.assignedTechnician?.fullName || 'Not assigned')}</td>
            <td>
                ${reportTicketActions(ticket, canModifyTickets, canStartTicket, canCloseTicket)}
            </td>
        </tr>
    `).join('');
}

function categoryChangeButton(ticket) {
    const canChange = currentUser.role === 'ADMIN' || currentUser.role === 'EMPLOYEE';
    if (!canChange) return serviceBadge(ticket.serviceCategory);
    return `
        <button class="category-link" type="button"
            onclick="showStatusUpdateModal(${ticket.id}, true)">
            ${serviceBadge(ticket.serviceCategory)}
        </button>
    `;
}

function showCategoryModal(ticketId, serviceCategory) {
    const ticket = ticketListCache.find(item => Number(item.id) === Number(ticketId));
    document.getElementById('categoryForm').reset();
    document.getElementById('categoryTicketId').value = ticketId;
    document.getElementById('categoryServiceCategory').value = serviceCategory || 'SERVICE';
    document.getElementById('categoryWarrantyClaimNumber').value = ticket?.warrantyClaimNumber || '';
    toggleCategoryTechnician();
    categoryModal.show();
}

function toggleCategoryTechnician() {
    const category = valueOf('categoryServiceCategory');
    document.getElementById('categoryTechnicianId').classList.toggle('d-none', category === 'WARRANTY');
    const claimNumber = document.getElementById('categoryWarrantyClaimNumber');
    claimNumber.classList.toggle('d-none', category !== 'WARRANTY');
    const expectedDate = document.getElementById('categoryExpectedVisitDate');
    const needsExpectedDate = category === 'SERVICE' || category === 'MAINTENANCE';
    expectedDate.classList.toggle('d-none', !needsExpectedDate);
    expectedDate.required = needsExpectedDate;
    if (!needsExpectedDate) {
        expectedDate.value = '';
    }
    if (category !== 'WARRANTY') {
        claimNumber.value = '';
    }
}

async function updateServiceCategory(event) {
    event.preventDefault();
    if (!validateRequiredForm(event.target, 'Please select service category and enter remarks.')) return;
    const id = valueOf('categoryTicketId');
    const button = event.submitter || event.target.querySelector('button[type="submit"]');
    await withButtonLoading(button, 'Updating...', async () => {
        const response = await fetch(`/api/tickets/${id}/category`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                serviceCategory: valueOf('categoryServiceCategory'),
                assignedTechnicianId: valueOf('categoryTechnicianId') ? Number(valueOf('categoryTechnicianId')) : null,
                expectedVisitDate: valueOf('categoryExpectedVisitDate') || null,
                warrantyClaimNumber: valueOf('categoryWarrantyClaimNumber') || null,
                remarks: valueOf('categoryRemarks')
            })
        });
        if (!response.ok) {
            alert(await errorMessage(response, 'Unable to update service category.'));
            return;
        }
        categoryModal.hide();
        await Promise.all([loadTickets(), loadTicketReport(), loadAllTicketReport()]);
    });
}

function reportTicketActions(ticket, canModifyTickets, canStartTicket, canCloseTicket) {
    const ticketJson = JSON.stringify(ticket);
    const actions = [];
    if (isResolvedStatus(ticket.status)) {
        actions.push('<span class="text-secondary small">Resolved</span>');
        if (canModifyTickets) {
            actions.push(`<button class="btn btn-sm btn-soft-primary" type="button" onclick="showReopenTicket(${ticket.id})">Reopen</button>`);
        }
    }
    if (canModifyTickets && !isResolvedStatus(ticket.status)) {
        actions.push(`<button class="btn btn-sm btn-soft-primary" type="button" onclick='editTicketFromReport(${ticketJson})'>Edit</button>`);
        actions.push(`<button class="btn btn-sm btn-soft-primary" type="button" onclick='showFollowUp(${ticketJson})'>Visit Log</button>`);
    }
    if (canStartTicket && ['ASSIGNED', 'VISIT_LOGGED'].includes(ticket.status)) {
        actions.push(`<button class="btn btn-sm btn-soft-primary" type="button" onclick="startTicket(${ticket.id}, this)">Start</button>`);
    }
    if (canCloseTicket && ticket.status === 'IN_PROGRESS') {
        actions.push(`<button class="btn btn-sm btn-primary" type="button" onclick="showCloseTicket(${ticket.id})">Resolve</button>`);
    }
    actions.push(`<button class="btn btn-sm btn-soft-primary" type="button" onclick="viewTicketLogs(${ticket.id}, this)">View Logs</button>`);
    if (hasMenuAccess('EDIT_HISTORY')) {
        actions.push(`<button class="btn btn-sm btn-soft-primary" type="button" onclick="showReportTicketHistory(${ticket.id}, this)">Edit History</button>`);
    }
    return actions.length
        ? `<div class="ticket-actions report-actions-inline">${actions.join('')}</div>`
        : '<span class="text-secondary small">No action</span>';
}

async function showReportTicketHistory(ticketId, button) {
    await withButtonLoading(button, 'Loading...', async () => {
        const histories = await fetchJson(`/api/tickets/${ticketId}/history`);
        document.querySelector('#ticketDetailsModal .modal-title').textContent = 'Ticket edit history';
        document.getElementById('ticketDetailsModalBody').innerHTML = `
            <div class="ticket-history report-history-modal">
                ${histories.length ? `
                    <details class="history-panel" open>
                        <summary>Edit history (${histories.length})</summary>
                        <div class="history-timeline">
                            ${histories.map((history, index) => historyTimelineItem(history, index)).join('')}
                        </div>
                    </details>
                ` : '<div class="history-empty">No edit history. Original ticket data is unchanged.</div>'}
            </div>
        `;
        ticketDetailsModal.show();
    });
}

function editTicketFromReport(ticket) {
    showMenu('TICKETS');
    editTicket(ticket);
}

function renderTicketReportPagination(report) {
    renderReportPagination('ticketReportPagination', report, loadTicketReport);
}

function renderReportPagination(elementId, report, loaderFunction) {
    const totalPages = report.totalPages || 0;
    const totalElements = report.totalElements || 0;
    const pageNumber = report.number || 0;
    const pagination = document.getElementById(elementId);
    if (totalPages <= 1) {
        pagination.innerHTML = `<span class="text-secondary small">Showing ${totalElements} ticket(s). Maximum 15 tickets per page.</span>`;
        return;
    }
    pagination.innerHTML = `
        <span class="text-secondary small">Page ${pageNumber + 1} of ${totalPages} | Total ${totalElements} tickets | 15 per page</span>
        <div class="pager-buttons">
            <button class="btn btn-sm btn-soft" type="button" onclick="${loaderFunction.name}(${pageNumber - 1})" ${pageNumber === 0 ? 'disabled' : ''}>Previous</button>
            <button class="btn btn-sm btn-soft-primary" type="button" onclick="${loaderFunction.name}(${pageNumber + 1})" ${pageNumber + 1 >= totalPages ? 'disabled' : ''}>Next</button>
        </div>
    `;
}

function renderClientPagination(elementId, totalElements, pageNumber, loaderFunction) {
    const pagination = document.getElementById(elementId);
    if (!pagination) return;
    const totalPages = Math.ceil(totalElements / rowsPerPage);
    if (totalElements === 0) {
        pagination.innerHTML = '';
        return;
    }
    if (totalPages <= 1) {
        pagination.innerHTML = `<span class="text-secondary small">Showing ${totalElements} record(s). Maximum 15 records per page.</span>`;
        return;
    }
    pagination.innerHTML = `
        <span class="text-secondary small">Page ${pageNumber + 1} of ${totalPages} | Total ${totalElements} records | 15 per page</span>
        <div class="pager-buttons">
            <button class="btn btn-sm btn-soft" type="button" onclick="${loaderFunction.name}(${pageNumber - 1})" ${pageNumber === 0 ? 'disabled' : ''}>Previous</button>
            <button class="btn btn-sm btn-soft-primary" type="button" onclick="${loaderFunction.name}(${pageNumber + 1})" ${pageNumber + 1 >= totalPages ? 'disabled' : ''}>Next</button>
        </div>
    `;
}

function hasReportsAccess() {
    const allowed = allowedMenus();
    return allowed.includes('REPORTS') || allowed.some(menu => reportMenuKeys().includes(menu));
}

function applyReportAccess() {
    const allowed = allowedMenus();
    document.querySelectorAll('[data-report-target]').forEach(button => {
        button.classList.toggle('d-none', !allowed.includes(button.dataset.reportTarget));
    });
    document.querySelectorAll('[data-report-section]').forEach(section => {
        section.classList.toggle('menu-denied', !allowed.includes(section.dataset.reportSection));
    });
    showReportSection(firstAllowedReport());
}

function firstAllowedReport() {
    const allowed = allowedMenus();
    return reportMenuKeys().find(report => allowed.includes(report)) || 'REPORT_ALL_TICKETS';
}

function showReportSection(report) {
    if (!allowedMenus().includes(report)) {
        report = firstAllowedReport();
    }
    document.querySelectorAll('[data-report-section]').forEach(section => {
        section.classList.toggle('d-none', section.dataset.reportSection !== report);
    });
    document.querySelectorAll('[data-report-target]').forEach(button => {
        button.classList.toggle('active', button.dataset.reportTarget === report);
    });
}

function reportMenuKeys() {
    return ['REPORT_ALL_TICKETS', 'REPORT_CATEGORY'];
}

function showUserSection(sectionName) {
    if (!userSectionAllowed(sectionName)) {
        sectionName = firstAllowedUserSection();
    }
    document.querySelectorAll('[data-user-section]').forEach(section => {
        section.classList.toggle('d-none', section.dataset.userSection !== sectionName);
    });
    document.querySelectorAll('[data-user-target]').forEach(button => {
        button.classList.toggle('active', button.dataset.userTarget === sectionName);
    });
}

function applyUserSectionAccess() {
    document.querySelectorAll('[data-user-target]').forEach(button => {
        button.classList.toggle('d-none', !userSectionAllowed(button.dataset.userTarget));
    });
    showUserSection(firstAllowedUserSection());
}

function userSectionAllowed(sectionName) {
    if (currentUser?.role !== 'ADMIN') return false;
    if (sectionName === 'ROLE_MASTER') return hasMenuAccess('ROLE_MASTER');
    return true;
}

function firstAllowedUserSection() {
    const first = Array.from(document.querySelectorAll('[data-user-target]'))
        .find(button => userSectionAllowed(button.dataset.userTarget));
    return first?.dataset.userTarget || 'CREATE_USER';
}

function renderStatusChart() {
    if (!currentStats) return;
    const chart = document.getElementById('statusChart');
    if (!chart) return;
    const rows = [
        ['New', currentStats.newTickets],
        ['Assigned', currentStats.assignedTickets],
        ['In progress', currentStats.inProgressTickets],
        ['Resolved', currentStats.closedTickets]
    ];
    chart.innerHTML = pieChartHtml(rows);
}

function renderDashboardPie() {
    if (!currentStats) return;
    const chart = document.getElementById('dashboardPieChart');
    if (!chart) return;
    chart.innerHTML = pieChartHtml([
        ['New', currentStats.newTickets],
        ['Assigned', currentStats.assignedTickets],
        ['In progress', currentStats.inProgressTickets],
        ['Resolved', currentStats.closedTickets]
    ]);
}

function pieChartHtml(rows) {
    // Build a CSS pie chart using conic-gradient.
    // Each ticket status gets one colored slice based on its percentage.
    const colors = ['#1455d9', '#0f766e', '#a15c07', '#16794c'];
    const total = rows.reduce((sum, [, value]) => sum + value, 0);
    if (total === 0) {
        return '<div class="empty-state">No ticket data available for chart.</div>';
    }
    let cursor = 0;
    const slices = rows.map(([, value], index) => {
        const start = cursor;
        cursor += (value / total) * 100;
        return `${colors[index]} ${start}% ${cursor}%`;
    }).join(', ');
    const legend = rows.map(([label, value], index) => `
        <div class="pie-legend-row">
            <span class="pie-dot" style="background:${colors[index]}"></span>
            <span>${label}</span>
            <strong>${value}</strong>
        </div>
    `).join('');
    return `
        <div class="pie-wrap">
            <div class="pie-chart" style="background: conic-gradient(${slices});">
                <div class="pie-center"><strong>${total}</strong><span>Total</span></div>
            </div>
            <div class="pie-legend">${legend}</div>
        </div>
    `;
}

async function fetchJson(url) {
    // Small helper used by many load functions to call backend and parse JSON.
    const response = await fetch(url);
    if (!response.ok) throw new Error(await errorMessage(response, `Unable to load data from ${url}.`));
    return response.json();
}

async function errorMessage(response, fallback) {
    // Spring Boot error responses are JSON. Show only the useful "message" text to users.
    const text = await response.text();
    if (!text) return fallback;
    try {
        const data = JSON.parse(text);
        const message = data.message || data.error || fallback;
        const status = data.status ? `Error ${data.status}: ` : '';
        return `${status}${message}`;
    } catch (error) {
        return text;
    }
}

async function withButtonLoading(button, loadingText, action) {
    const finishLoading = setButtonLoading(button, loadingText);
    try {
        await action();
    } finally {
        finishLoading();
    }
}

function setButtonLoading(button, loadingText) {
    // Disable clicked button and show a spinner until the backend finishes.
    if (!button) return () => {};
    if (button.dataset.loading === 'true') return () => {};
    button.dataset.loading = 'true';
    button.dataset.originalHtml = button.innerHTML;
    button.disabled = true;
    button.innerHTML = `<span class="spinner-border spinner-border-sm me-2" aria-hidden="true"></span>${loadingText}`;
    return () => {
        button.disabled = false;
        button.innerHTML = button.dataset.originalHtml || button.innerHTML;
        delete button.dataset.loading;
        delete button.dataset.originalHtml;
    };
}

function markRequiredFields() {
    // Add a red star to every label connected with a required input/select/textarea.
    document.querySelectorAll('input[required], select[required], textarea[required]').forEach(field => {
        const container = field.closest('[class*="col-"]');
        let label = document.querySelector(`label[for="${field.id}"]`)
            || (field.previousElementSibling?.matches?.('label.form-label') ? field.previousElementSibling : null)
            || container?.querySelector('.form-label');
        if (!label && field.type !== 'hidden') {
            const labelText = field.placeholder || field.id;
            field.insertAdjacentHTML('beforebegin', `<label class="form-label">${escapeHtml(labelText)}</label>`);
            label = field.previousElementSibling;
        }
        if (label && !label.querySelector('.required-star')) {
            label.insertAdjacentHTML('beforeend', '<span class="required-star">*</span>');
        }
    });
}

function validateRequiredForm(form, message) {
    const requiredFields = Array.from(form.querySelectorAll('input[required], select[required], textarea[required]'));
    const emptyFields = requiredFields.filter(field => !String(field.value || '').trim());
    requiredFields.forEach(field => field.classList.toggle('field-error', emptyFields.includes(field)));
    if (emptyFields.length) {
        alert(message);
        emptyFields[0].focus();
        return false;
    }
    return true;
}

function addParam(params, key, value) {
    if (value) params.set(key, value);
}

function valueOf(id) {
    return document.getElementById(id).value;
}

function normalizeTicketValue(field, value) {
    // Empty technician means "assign later"; otherwise backend expects a number id.
    if (field === 'assignedTechnicianId') {
        return value ? Number(value) : null;
    }
    return value || null;
}

function badge(value) {
    const label = statusLabel(value);
    const css = isResolvedStatus(value) ? 'badge-good' : value === 'NEW' || value === 'REOPENED' ? 'badge-warn' : 'badge-info';
    return `<span class="badge-status ${css}">${label}</span>`;
}

function statusLabel(value) {
    if (value === 'CLOSED') return 'Closed';
    if (value === 'RESOLVED') return 'Resolved';
    if (value === 'VISIT_LOGGED') return 'Visit logged';
    if (value === 'IN_PROGRESS') return 'In progress';
    return String(value || 'Unknown').replaceAll('_', ' ');
}

function isResolvedStatus(value) {
    return value === 'RESOLVED' || value === 'CLOSED';
}

function priorityBadge(value) {
    const css = value === 'Emergency' || value === 'High' ? 'badge-bad' : value === 'Low' ? 'badge-good' : 'badge-warn';
    return `<span class="badge-status ${css}">${escapeHtml(value)}</span>`;
}

function serviceBadge(value) {
    const label = value === 'WARRANTY' ? 'Warranty' : value === 'MAINTENANCE' ? 'Maintenance' : 'Service';
    const css = value === 'WARRANTY' ? 'badge-info' : value === 'MAINTENANCE' ? 'badge-good' : 'badge-warn';
    return `<span class="badge-status ${css}">${label}</span>`;
}

function serviceSummary(ticket) {
    if (ticket.serviceCategory === 'WARRANTY') {
        return `Warranty: ${ticket.warrantyCompanyName || 'Company not set'} | Claim: ${ticket.warrantyClaimNumber || 'To create'} | Valid until: ${ticket.warrantyValidUntil || 'Not set'}`;
    }
    if (ticket.serviceCategory === 'MAINTENANCE') {
        return `Maintenance: ${ticket.maintenancePlanName || 'Plan not set'} | Due: ${ticket.maintenanceDueDate || 'Not set'}`;
    }
    return 'General service ticket';
}

function formatDate(value) {
    if (!value) return 'Not set';
    return String(value).slice(0, 10);
}

function formatDateTime(value) {
    if (!value) return 'Not set';
    return String(value).replace('T', ' ').slice(0, 19);
}

function formatHistoryDate(value) {
    if (!value) return 'Not set';
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return String(value).slice(0, 10);
    return date.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });
}

function formatHistoryTime(value) {
    if (!value) return '';
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return String(value).slice(11, 16);
    return date.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' });
}

function formatDateInput(date) {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
}

function escapeHtml(value) {
    // Protect UI from displaying raw HTML typed into customer/product fields.
    return String(value ?? '').replace(/[&<>"']/g, char => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[char]));
}
