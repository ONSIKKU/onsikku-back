"use strict";

const countFormat = new Intl.NumberFormat("ko-KR");
const dateFormat = new Intl.DateTimeFormat("sv-SE", {
  timeZone: "Asia/Seoul",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
  hour: "2-digit",
  minute: "2-digit"
});

const targetTypes = { MEMBER: "회원", ANSWER: "답변", COMMENT: "댓글" };
const reportReasons = {
  SPAM: "스팸 및 홍보성 콘텐츠",
  INAPPROPRIATE_CONTENT: "부적절한 콘텐츠",
  ABUSIVE_LANGUAGE: "욕설·비방 및 혐오 표현",
  PRIVACY_VIOLATION: "개인정보 노출",
  OTHER: "기타"
};

const views = {
  overview: { title: "운영 현황", description: "서비스 이용 현황과 최근 접수된 신고를 확인하세요." },
  members: {
    title: "회원 관리",
    description: "회원의 소속 가족, 가입 방식, 계정 상태를 확인하세요.",
    metric: "전체 회원",
    icon: "member",
    search: "닉네임 또는 가족 이름",
    columns: ["닉네임", "가입 방식", "상태", "가족", "가입일"],
    cells: (row) => [
      element("strong", null, present(row.name)),
      present({ KAKAO: "카카오", APPLE: "Apple" }[row.socialType] ?? row.socialType),
      accountStatus(row.status),
      present(row.familyName),
      dateCell(row.createdAt)
    ],
    cellClasses: ["cell-main", "", "", "", "cell-time"]
  },
  families: {
    title: "가족 관리",
    description: "가족 그룹의 상태, 활동 회원 수, 답변 활동을 확인하세요.",
    metric: "전체 가족",
    icon: "family",
    search: "가족 이름",
    columns: ["가족 이름", "활동 회원", "답변 건수", "마지막 답변일", "상태", "생성일"],
    cells: (row) => [
      element("strong", null, present(row.name)),
      Number.isFinite(row.memberCount) ? countFormat.format(row.memberCount) + "명" : "—",
      Number.isFinite(row.answerCount) ? countFormat.format(row.answerCount) + "건" : "—",
      dateCell(row.lastAnsweredAt),
      accountStatus(row.status),
      dateCell(row.createdAt)
    ],
    cellClasses: ["cell-main", "", "cell-number", "cell-time", "", "cell-time"]
  },
  questions: {
    title: "질문 관리",
    description: "서비스 질문의 내용, 카테고리, 활성 상태를 확인하세요.",
    metric: "전체 질문",
    icon: "question",
    search: "질문 내용, 카테고리 또는 ID",
    columns: ["질문", "카테고리", "상태", "질문 ID", "등록일"],
    cells: (row) => [
      present(row.content),
      present(row.category),
      questionStatus(row.active),
      present(row.id),
      dateCell(row.createdAt)
    ],
    cellClasses: ["cell-main", "", "", "cell-id", "cell-time"]
  },
  reports: {
    title: "신고 내역",
    description: "접수된 신고의 사유와 신고 대상을 확인하세요.",
    metric: "전체 신고",
    icon: "flag",
    columns: ["대상 유형", "신고 사유", "대상 ID", "접수일", "상세"],
    cellClasses: ["", "cell-main", "cell-id", "cell-time", "cell-actions"]
  }
};

function element(tag, className, value) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (value !== undefined) node.textContent = value;
  return node;
}

function button(label, style = "outline") {
  const node = element("button", "button button-" + style, label);
  node.type = "button";
  return node;
}

function present(value) {
  return value === null || value === undefined || value === "" ? "—" : value;
}

function dateCell(value) {
  if (!value) return "—";
  const time = element("time");
  time.dateTime = value;
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(value) && !/(Z|[+-]\d\d:\d\d)$/.test(value)) {
    time.textContent = value.slice(0, 16).replace("T", " ");
  } else {
    const instant = new Date(value);
    time.textContent = Number.isNaN(instant.getTime()) ? value : dateFormat.format(instant);
  }
  return time;
}

function accountStatus(value) {
  if (value === "ACTIVE") return element("span", "badge badge-active", "활동 중");
  if (value === "WITHDRAWN") return element("span", "badge", "탈퇴");
  return present(value);
}

function questionStatus(active) {
  if (active === true) return element("span", "badge badge-active", "활성");
  if (active === false) return element("span", "badge", "비활성");
  return "—";
}

function reportType(type) {
  return element("span", "badge badge-" + String(type).toLowerCase(), present(targetTypes[type] ?? type));
}

function statusBlock(message, retry) {
  const state = element("div", "state");
  state.append(element("p", null, message));
  if (retry) {
    const retryButton = button("다시 시도");
    retryButton.addEventListener("click", retry);
    state.append(retryButton);
  }
  return state;
}

async function requestJson(path, { signal, loginPage = false } = {}) {
  const response = await fetch(path, {
    headers: { Accept: "application/json" },
    cache: "no-store",
    signal
  });
  const redirectedToLogin = response.redirected && new URL(response.url).pathname === "/admin/login";
  if (!loginPage && (response.status === 401 || redirectedToLogin)) {
    window.location.replace("/admin/login");
    throw new DOMException("Session expired", "AbortError");
  }
  if (!response.ok) throw new Error("Admin request failed: " + response.status);
  return response.json();
}

function initializeLogin() {
  const form = document.querySelector(".login-form");
  const field = document.querySelector("#login-csrf");
  const submit = document.querySelector("#login-submit");
  const retry = document.querySelector("#login-retry");
  const message = document.querySelector("#login-message");
  const params = new URLSearchParams(window.location.search);

  function showMessage(text, isError = false) {
    message.textContent = text;
    message.hidden = !text;
    message.classList.toggle("notice-error", isError);
  }

  async function connect() {
    submit.disabled = true;
    retry.hidden = true;
    field.value = "";
    if (params.has("error")) {
      showMessage("아이디 또는 비밀번호를 다시 확인해 주세요.", true);
    } else if (params.has("logout")) {
      showMessage("로그아웃되었습니다.");
    } else {
      showMessage("");
    }
    try {
      const { parameterName, token } = await requestJson("/admin/api/csrf", { loginPage: true });
      if (!token) throw new Error("Missing login token");
      field.name = parameterName ?? "_csrf";
      field.value = token;
      submit.disabled = false;
    } catch {
      showMessage("로그인 화면을 연결하지 못했습니다. 잠시 후 다시 시도해 주세요.", true);
      retry.hidden = false;
    }
  }

  form.addEventListener("submit", (event) => {
    if (!field.value || submit.disabled) {
      event.preventDefault();
      return;
    }
    submit.disabled = true;
  });
  retry.addEventListener("click", connect);
  window.addEventListener("pageshow", (event) => {
    if (event.persisted) connect();
  });
  connect();
}

function makeTable(config, rows, cells) {
  const scroll = element("div", "table-scroll");
  scroll.tabIndex = 0;
  scroll.setAttribute("role", "region");
  scroll.setAttribute("aria-label", config.title + " 표");
  const table = element("table");
  const head = table.createTHead().insertRow();
  config.columns.forEach((label) => {
    const column = element("th", null, label);
    column.scope = "col";
    head.append(column);
  });
  const body = table.createTBody();
  rows.forEach((item) => {
    const row = body.insertRow();
    cells(item).forEach((value, index) => {
      const cell = row.insertCell();
      cell.className = config.cellClasses[index];
      cell.append(value);
    });
  });
  scroll.append(table);
  return scroll;
}

function panel(title, action) {
  const section = element("section", "panel");
  const heading = element("div", "panel-heading");
  heading.append(element("h2", null, title));
  if (action) heading.append(action);
  section.append(heading);
  return section;
}

function initializeDashboard() {
  const main = document.querySelector("#main");
  const page = document.querySelector("#page-view");
  const title = document.querySelector("#page-title");
  const description = document.querySelector("#page-description");
  const crumb = document.querySelector("#crumb");
  const links = document.querySelectorAll("[data-view]");
  const refresh = document.querySelector("#refresh-button");
  const announcer = document.querySelector("#announcer");
  const logoutCsrf = document.querySelector("#logout-csrf");
  const logoutButton = document.querySelector("#logout-button");
  let currentView;
  let activeLoad;
  let refreshView;
  let loadReportDetail;

  function getView() {
    const hash = window.location.hash.slice(1);
    return Object.hasOwn(views, hash) ? hash : "overview";
  }

  function beginLoad() {
    activeLoad?.abort();
    activeLoad = new AbortController();
    return activeLoad.signal;
  }

  function announce(text) {
    announcer.textContent = text;
  }

  function reportCells(row) {
    const targetId = element("span", null, row.targetId ? row.targetId.slice(0, 8) + "…" : "—");
    if (row.targetId) targetId.title = row.targetId;
    const action = button("상세 보기", "subtle");
    action.classList.add("row-action");
    action.addEventListener("click", () => showReportDetail(row.id, action));
    return [reportType(row.targetType), present(reportReasons[row.reason] ?? row.reason), targetId, dateCell(row.createdAt), action];
  }

  function showReportDetail(id, trigger) {
    loadReportDetail?.abort();
    const controller = new AbortController();
    loadReportDetail = controller;
    const dialog = element("dialog", "report-dialog");
    const heading = element("div", "dialog-heading");
    const dialogTitle = element("h2", null, "신고 상세");
    dialogTitle.id = "report-dialog-title";
    dialog.setAttribute("aria-labelledby", dialogTitle.id);
    const closeForm = element("form");
    closeForm.method = "dialog";
    const close = button("닫기");
    close.type = "submit";
    close.autofocus = true;
    closeForm.append(close);
    heading.append(dialogTitle, closeForm);
    const content = element("div", "dialog-content");
    dialog.append(heading, content);
    dialog.addEventListener("close", () => {
      controller.abort();
      dialog.remove();
      if (trigger.isConnected) trigger.focus();
    });
    document.body.append(dialog);
    dialog.showModal();

    async function load() {
      content.setAttribute("aria-busy", "true");
      content.replaceChildren(statusBlock("신고 상세를 불러오는 중입니다."));
      try {
        const report = await requestJson("/admin/api/reports/" + encodeURIComponent(id), { signal: controller.signal });
        if (controller.signal.aborted) return;
        const details = element("dl", "detail-list");
        const fields = [
          ["대상 유형", reportType(report.targetType)],
          ["신고 사유", present(reportReasons[report.reason] ?? report.reason)],
          ["접수일", dateCell(report.createdAt)],
          ["대상 닉네임", present(report.targetName)],
          ["대상 ID", present(report.targetId)],
          ["신고자 ID", present(report.reporterId)],
          ["신고 ID", present(report.id)]
        ];
        fields.forEach(([label, value]) => {
          const data = element("dd");
          data.append(value);
          details.append(element("dt", null, label), data);
        });
        content.replaceChildren(details);
        if (!report.targetAvailable) {
          const preview = element("div", "detail-preview");
          preview.append(element("p", null, "현재 신고 대상을 확인할 수 없습니다."));
          content.append(preview);
        } else if (report.targetPreview) {
          const preview = element("div", "detail-preview");
          preview.append(element("h3", null, "신고된 내용"), element("p", null, report.targetPreview));
          content.append(preview);
        }
      } catch (error) {
        if (error.name !== "AbortError") content.replaceChildren(statusBlock("신고 상세를 불러오지 못했습니다.", load));
      } finally {
        if (!controller.signal.aborted) content.setAttribute("aria-busy", "false");
      }
    }
    load();
  }

  function renderOverview() {
    const metrics = element("div", "metrics");
    const amounts = {};
    const cards = ["members", "families", "questions", "reports"].map((key) => ({
      key, label: views[key].metric, icon: views[key].icon, href: "#" + key
    }));
    cards.push({ key: "soloFamiliesAnsweredLast7Days", label: "최근 7일 답변한 1인 가족", icon: "family" });
    cards.forEach(({ key, label, icon: iconName, href }) => {
      const card = element(href ? "a" : "div", "metric-card");
      if (href) card.href = href;
      card.dataset.metric = key;
      const icon = element("span", "metric-icon");
      const iconContent = element("span", "icon icon-" + iconName, iconName === "question" ? "?" : undefined);
      icon.setAttribute("aria-hidden", "true");
      icon.append(iconContent);
      amounts[key] = element("span", "metric-amount", "—");
      card.append(icon, element("span", "metric-label", label), amounts[key]);
      metrics.append(card);
    });
    const allReports = element("a", "button button-subtle", "전체 보기");
    allReports.href = "#reports";
    const recent = panel("최근 접수된 신고", allReports);
    const reportList = element("div");
    const overviewError = element("div");
    recent.append(reportList);
    page.replaceChildren(metrics, overviewError, recent);

    async function load() {
      const signal = beginLoad();
      page.setAttribute("aria-busy", "true");
      reportList.replaceChildren(statusBlock("신고 내역을 불러오는 중입니다."));
      overviewError.replaceChildren();
      const [counts, reports] = await Promise.allSettled([
        requestJson("/admin/api/overview", { signal }),
        requestJson("/admin/api/reports?page=0", { signal })
      ]);
      if (signal.aborted) return;
      if (counts.status === "fulfilled") {
        Object.entries(amounts).forEach(([key, node]) => {
          node.textContent = Number.isFinite(counts.value[key]) ? countFormat.format(counts.value[key]) : "—";
        });
      } else if (counts.reason.name !== "AbortError") {
        overviewError.replaceChildren(statusBlock("운영 현황을 불러오지 못했습니다.", load));
      }
      if (reports.status === "fulfilled") {
        const rows = reports.value.items.slice(0, 5);
        const recentReports = rows.length ? makeTable(views.reports, rows, reportCells) : statusBlock("접수된 신고가 없습니다.");
        reportList.replaceChildren(recentReports);
      } else if (reports.reason.name !== "AbortError") {
        reportList.replaceChildren(statusBlock("신고 내역을 불러오지 못했습니다.", load));
      }
      page.setAttribute("aria-busy", "false");
      announce("운영 현황 표시가 갱신되었습니다.");
    }

    refreshView = load;
    load();
  }

  function renderCollection(key) {
    const config = views[key];
    const section = panel(key === "reports" ? "전체 신고" : config.title.replace(" 관리", " 목록"));
    const toolbar = element("div", "toolbar");
    const result = element("div");
    let query = "";
    let targetType = "";
    let currentPage = 0;

    if (config.search) {
      const form = element("form", "search-form");
      form.setAttribute("role", "search");
      const group = element("div", "input-group");
      const input = element("input", "input");
      input.id = "list-search";
      input.type = "search";
      input.placeholder = config.search;
      input.maxLength = 100;
      const label = element("label", null, "검색어");
      label.htmlFor = input.id;
      const submit = button("검색", "primary");
      submit.type = "submit";
      const reset = button("초기화", "subtle");
      reset.hidden = true;
      group.append(label, input);
      form.append(group, submit, reset);
      form.addEventListener("submit", (event) => {
        event.preventDefault();
        query = input.value.trim();
        reset.hidden = !query;
        load(0);
      });
      reset.addEventListener("click", () => {
        input.value = "";
        query = "";
        reset.hidden = true;
        input.focus();
        load(0);
      });
      toolbar.append(form);
    } else {
      const group = element("div", "input-group filter");
      const select = element("select", "input");
      select.id = "report-type";
      const label = element("label", null, "대상 유형");
      label.htmlFor = select.id;
      select.add(new Option("전체", ""));
      Object.entries(targetTypes).forEach(([value, text]) => select.add(new Option(text, value)));
      select.addEventListener("change", () => {
        targetType = select.value;
        load(0);
      });
      group.append(label, select);
      toolbar.append(group);
    }

    const footer = element("div", "panel-footer");
    const total = element("span");
    const pagination = element("div", "pagination");
    pagination.setAttribute("role", "group");
    pagination.setAttribute("aria-label", "목록 페이지");
    const previous = button("이전");
    const next = button("다음");
    const pageCount = element("span", "page-count");
    previous.addEventListener("click", () => load(currentPage - 1));
    next.addEventListener("click", () => load(currentPage + 1));
    pagination.append(previous, pageCount, next);
    footer.hidden = true;
    footer.append(total, pagination);
    section.append(toolbar, result, footer);
    page.replaceChildren(section);
    page.setAttribute("aria-busy", "false");

    async function load(index) {
      const signal = beginLoad();
      const params = new URLSearchParams({ page: index });
      if (query) params.set("query", query);
      if (targetType) params.set("targetType", targetType);
      result.setAttribute("aria-busy", "true");
      previous.disabled = true;
      next.disabled = true;
      result.replaceChildren(statusBlock("목록을 불러오는 중입니다."));
      try {
        const data = await requestJson("/admin/api/" + key + "?" + params, { signal });
        if (signal.aborted) return;
        currentPage = data.page;
        const cells = key === "reports" ? reportCells : config.cells;
        const items = data.items.length
          ? makeTable(config, data.items, cells)
          : statusBlock(query || targetType ? "조건에 맞는 결과가 없습니다." : "표시할 내역이 없습니다.");
        result.replaceChildren(items);
        total.textContent = "총 " + countFormat.format(data.totalElements) + "건";
        pageCount.textContent = countFormat.format(data.page + 1) + " / " + countFormat.format(data.totalPages);
        pagination.hidden = data.totalPages <= 1;
        previous.disabled = data.page <= 0;
        next.disabled = data.page + 1 >= data.totalPages;
        footer.hidden = false;
        announce(total.textContent);
      } catch (error) {
        if (error.name === "AbortError") return;
        footer.hidden = true;
        result.replaceChildren(statusBlock("목록을 불러오지 못했습니다.", () => load(index)));
        announce("목록을 불러오지 못했습니다.");
      } finally {
        if (!signal.aborted) result.setAttribute("aria-busy", "false");
      }
    }

    refreshView = () => load(currentPage);
    load(0);
  }

  function navigate(key) {
    const config = views[key];
    currentView = key;
    title.textContent = config.title;
    crumb.textContent = config.title;
    description.textContent = config.description;
    document.title = config.title + " | 온식구 운영 콘솔";
    links.forEach((link) => {
      if (link.dataset.view === key) link.setAttribute("aria-current", "page");
      else link.removeAttribute("aria-current");
    });
    if (key === "overview") renderOverview();
    else renderCollection(key);
  }

  async function connect() {
    page.setAttribute("aria-busy", "true");
    page.replaceChildren(statusBlock("관리자 세션을 확인하는 중입니다."));
    try {
      const session = await requestJson("/admin/api/session");
      if (!session.csrfToken) throw new Error("Missing session token");
      document.querySelector("#admin-username").textContent = session.username;
      logoutCsrf.name = session.csrfParameterName ?? "_csrf";
      logoutCsrf.value = session.csrfToken;
      logoutButton.disabled = false;
      refresh.disabled = false;
      navigate(getView());
    } catch (error) {
      if (error.name === "AbortError") return;
      const state = panel("연결 오류");
      state.append(statusBlock("관리자 화면에 연결하지 못했습니다.", connect));
      page.replaceChildren(state);
      page.setAttribute("aria-busy", "false");
    }
  }

  const skip = document.querySelector(".skip-link");
  skip.addEventListener("click", (event) => {
    event.preventDefault();
    main.focus();
  });
  refresh.addEventListener("click", () => refreshView?.());
  window.addEventListener("hashchange", () => {
    const key = getView();
    if (currentView && key !== currentView) {
      navigate(key);
      main.focus();
    }
  });
  connect();
}

if (document.body.dataset.screen === "login") initializeLogin();
if (document.body.dataset.screen === "dashboard") initializeDashboard();
