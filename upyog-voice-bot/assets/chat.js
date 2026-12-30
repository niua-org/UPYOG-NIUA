// assets/chat.js — Chat UI, State Management, Authentication, and Message Dispatching

// ============== REDIS LOGIN LOGIC ==============
const isLocal = window.location.hostname === 'localhost' || window.location.hostname === '127.0.0.1';
let conversationSessionId = null;

// ============== STATE ==============
let currentState = (typeof States !== 'undefined') ? States.IDLE : "IDLE";
let sessionActive = false;
window.isMicActive = function () {
  const sessionBtn = document.getElementById('session-toggle-btn');
  const btnActive = sessionBtn ? sessionBtn.classList.contains('active') : false;
  return Boolean((typeof sessionActive !== 'undefined' && sessionActive) || btnActive);
};
const _savedSpeechLang = (typeof localStorage !== 'undefined' && localStorage.getItem('upyog_speech_lang')) || 'en';
let currentLang = (_savedSpeechLang === 'hi' || _savedSpeechLang === 'en') ? _savedSpeechLang : 'en';
let currentFetch = null;

/**
 * Maps internal language code ("hi" or "en") to BCP-47 SpeechRecognition tag ("hi-IN" / "en-IN").
 *
 * @param {string} [lang] - Optional language code override.
 * @returns {string} BCP-47 locale tag.
 */
function getSpeechRecognitionLang(lang) {
  const code = lang || currentLang || 'en';
  return code === 'hi' ? 'hi-IN' : 'en-IN';
}

/**
 * Sets and persists the active speech language ("en" or "hi"), updates header/settings UI,
 * and restarts active recognition if currently in LISTENING state.
 *
 * @param {string} lang - Target language code ("en" or "hi").
 * @returns {void}
 */
function setSpeechLanguage(lang) {
  const normalized = (lang === 'hi' || lang === 'en') ? lang : 'en';
  currentLang = normalized;
  try {
    localStorage.setItem('upyog_speech_lang', normalized);
  } catch (e) { }

  document.querySelectorAll('.lang-btn').forEach(btn => {
    const isActive = btn.dataset.lang === normalized;
    btn.classList.toggle('active', isActive);
    btn.setAttribute('aria-pressed', String(isActive));
  });

  const langPreference = document.getElementById('lang-preference');
  if (langPreference && langPreference.value !== normalized) {
    langPreference.value = normalized;
  }

  const targetSpeechLang = getSpeechRecognitionLang(normalized);
  console.info('[UPYOG SPEECH] Selected speech recognition language:', targetSpeechLang);

  // If mic is currently active & listening, restart through createAndStartRecognition() so Bhashini mode & non-WebSpeech browsers are preserved
  if (sessionActive && currentState === States.LISTENING && typeof createAndStartRecognition === 'function') {
    if (typeof destroyRecognition === 'function') destroyRecognition();
    createAndStartRecognition();
  } else if (typeof recognition !== 'undefined' && recognition) {
    recognition.lang = targetSpeechLang;
  }
}

let turnCount = 0;
let lastDetectedLang = 'en';

let API_URL = window.location.origin;
if (window.location.pathname.includes('/upyog-voice-bot')) {
  API_URL += '/upyog-voice-bot';
} else if (window.location.pathname.includes('/upyog-voice')) {
  API_URL += '/upyog-voice';
}

let NIAUTT_REQUEST_INFO = {};


function ensureSessionId() {
  if (!conversationSessionId) {
    const savedPhone = localStorage.getItem("upyog_redis_phone");
    const savedToken = localStorage.getItem("upyog_auth_token");
    if (savedPhone && savedToken && savedPhone.length === 10 && /^\d+$/.test(savedPhone)) {
      conversationSessionId = sessionStorage.getItem("upyog_active_session");
      if (!conversationSessionId || !conversationSessionId.includes(savedPhone)) {
        conversationSessionId = `user_${savedPhone}_${Math.random().toString(36).substring(2, 9)}`;
        sessionStorage.setItem("upyog_active_session", conversationSessionId);
      }
    } else {
      conversationSessionId = sessionStorage.getItem("upyog_active_session");
      if (!conversationSessionId || !conversationSessionId.startsWith("guest_")) {
        conversationSessionId = `guest_${Math.random().toString(36).substring(2, 9)}`;
        sessionStorage.setItem("upyog_active_session", conversationSessionId);
      }
    }
  }
  return conversationSessionId;
}

function openLoginModal() {
  if (!isLocal) return; // Never show login popup modal on external/testing/production environments
  const modal = document.getElementById("phone-login-modal");
  if (modal) {
    modal.style.display = "flex";
    showMobileScreen();
  }
}

function closeLoginModal() {
  const modal = document.getElementById("phone-login-modal");
  if (modal) modal.style.display = "none";
}

function handleLoginKeyPress(event) {
  if (event.key === "Enter") handlePhoneLogin();
}

function handleOtpKeyPress(event) {
  if (event.key === "Enter") handleOtpVerify();
}

function showMobileScreen() {
  const mobileScreen = document.getElementById("login-mobile-screen");
  const otpScreen = document.getElementById("login-otp-screen");
  const loginError = document.getElementById("login-error");
  const otpError = document.getElementById("otp-error");
  if (mobileScreen) mobileScreen.style.display = "block";
  if (otpScreen) otpScreen.style.display = "none";
  if (loginError) loginError.style.display = "none";
  if (otpError) otpError.style.display = "none";
  setTimeout(() => {
    const phoneInput = document.getElementById("phone-input");
    if (phoneInput) phoneInput.focus();
  }, 100);
}

async function handlePhoneLogin() {
  const phoneInput = document.getElementById("phone-input");
  const phone = phoneInput ? phoneInput.value.trim() : "";
  const errorText = document.getElementById("login-error");
  const phoneRegex = /^[0-9]{10}$/;

  if (!phoneRegex.test(phone)) {
    if (errorText) {
      errorText.style.display = "block";
      errorText.textContent = "Invalid phone number. Must be 10 digits.";
    }
    return;
  }
  if (errorText) errorText.style.display = "none";

  try {
    const activeBaseUrl = getActiveBaseUrl();
    const response = await fetch(`${API_URL}/api/send-otp`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        ...(activeBaseUrl ? { "X-UPYOG-Base-Url": activeBaseUrl } : {})
      },
      body: JSON.stringify({
        mobile: phone,
        base_url: activeBaseUrl || undefined
      })
    });
    const data = await response.json();
    let errorMsg = null;
    if (data.error) {
      if (typeof data.error === 'object') {
        errorMsg = data.error.message || data.error.description || JSON.stringify(data.error);
      } else {
        errorMsg = data.error;
      }
    } else if (data.Errors && data.Errors.length > 0) {
      errorMsg = data.Errors[0].message || data.Errors[0].code;
    }

    if (errorMsg) {
      if (errorText) {
        errorText.style.display = "block";
        errorText.textContent = (typeof errorMsg === 'string' && errorMsg.length < 70 && !errorMsg.includes('{') && !errorMsg.includes('Exception'))
          ? errorMsg
          : "Failed to send OTP. Please verify your 10-digit mobile number and try again.";
      }
      return;
    }

    localStorage.setItem("upyog_redis_phone", phone);
    const mobileScreen = document.getElementById("login-mobile-screen");
    const otpScreen = document.getElementById("login-otp-screen");
    if (mobileScreen) mobileScreen.style.display = "none";
    if (otpScreen) otpScreen.style.display = "block";
    setTimeout(() => {
      const otpInput = document.getElementById("otp-input");
      if (otpInput) otpInput.focus();
    }, 100);
  } catch (err) {
    if (errorText) {
      errorText.style.display = "block";
      errorText.textContent = "Error sending OTP. Please try again.";
    }
  }
}

async function handleOtpVerify() {
  const otpInput = document.getElementById("otp-input");
  const otp = otpInput ? otpInput.value.trim() : "";
  const errorText = document.getElementById("otp-error");
  const phone = localStorage.getItem("upyog_redis_phone");

  if (otp.length !== 6 || !/^\d+$/.test(otp)) {
    if (errorText) {
      errorText.style.display = "block";
      errorText.textContent = "OTP must be 6 digits.";
    }
    return;
  }
  if (errorText) errorText.style.display = "none";

  try {
    const activeBaseUrl = getActiveBaseUrl();
    const response = await fetch(`${API_URL}/api/verify-otp`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        ...(activeBaseUrl ? { "X-UPYOG-Base-Url": activeBaseUrl } : {})
      },
      body: JSON.stringify({
        mobile: phone,
        otp: otp,
        base_url: activeBaseUrl || undefined
      })
    });
    if (!response.ok) {
      const errData = await response.json().catch(() => ({}));
      let errMsg = "Invalid OTP. Please check the 6-digit code and try again.";
      if (errData && errData.error && typeof errData.error === 'string' && errData.error.length < 70 && !errData.error.includes('{') && !errData.error.includes('Exception')) {
        errMsg = errData.error;
      }
      if (errorText) {
        errorText.style.display = "block";
        errorText.textContent = errMsg;
      }
      return;
    }
    const data = await response.json();

    localStorage.setItem("upyog_auth_token", data.access_token);
    localStorage.setItem("upyog_redis_phone", phone);
    localStorage.setItem("upyog_user_info", JSON.stringify(data.user_info));

    const sessionId = `user_${phone}_${Math.random().toString(36).substring(2, 9)}`;
    sessionStorage.setItem("upyog_active_session", sessionId);
    const modal = document.getElementById("phone-login-modal");
    if (modal) modal.style.display = "none";
    activateUser(sessionId, false);
  } catch (err) {
    if (errorText) {
      errorText.style.display = "block";
      errorText.textContent = "Error verifying OTP. Please try again.";
    }
  }
}

function bindFileAttachment() {
  const attachBtn = document.getElementById('attach-btn');
  const globalFileInput = document.getElementById('global-file-input');

  if (attachBtn && !attachBtn.dataset.bound) {
    attachBtn.dataset.bound = "true";
    attachBtn.addEventListener('click', () => {
      if (globalFileInput) globalFileInput.click();
    });
  }

  if (globalFileInput && !globalFileInput.dataset.bound) {
    globalFileInput.dataset.bound = "true";
    globalFileInput.addEventListener('change', (e) => {
      const file = e.target.files[0];
      if (file) {
        const reader = new FileReader();
        reader.onload = function (evt) {
          const base64Data = evt.target.result;
          sendQuery('', file.name, base64Data, "Uploaded document: " + file.name);
        };
        reader.readAsDataURL(file);
        globalFileInput.value = "";
      }
    });
  }
}

function activateGuest(sessionId) {
  conversationSessionId = sessionId;
  console.log("Guest session active:", conversationSessionId);

  bindFileAttachment();

  const textInput = document.getElementById('text-input');
  const sendBtn = document.getElementById('send-text-btn');
  const sessionToggleBtn = document.getElementById('session-toggle-btn');
  const attachBtn = document.getElementById('attach-btn');

  if (textInput) {
    textInput.disabled = false;
    textInput.placeholder = "Ask anything about UPYOG services...";
  }
  if (sendBtn) sendBtn.disabled = false;
  if (sessionToggleBtn) sessionToggleBtn.disabled = false;
  if (attachBtn) attachBtn.disabled = false;

  const header = document.getElementById("main-header");
  if (header) {
    header.style.display = "flex";
    header.classList.toggle("header--compact", !isLocal);
  }
  const loginBtn = document.getElementById("login-btn");
  const logoutBtn = document.getElementById("logout-btn");
  if (loginBtn) loginBtn.style.display = isLocal ? "inline-block" : "none";
  if (logoutBtn) logoutBtn.style.display = "none";
}

function activateUser(sessionId, sendGreeting = false) {
  conversationSessionId = sessionId;
  console.log("Memory active for session:", conversationSessionId);

  bindFileAttachment();

  const textInput = document.getElementById('text-input');
  const sendBtn = document.getElementById('send-text-btn');
  const sessionToggleBtn = document.getElementById('session-toggle-btn');
  const attachBtn = document.getElementById('attach-btn');

  if (textInput) {
    textInput.disabled = false;
    textInput.placeholder = "Ask anything about UPYOG services...";
  }
  if (sendBtn) sendBtn.disabled = false;
  if (sessionToggleBtn) sessionToggleBtn.disabled = false;
  if (attachBtn) attachBtn.disabled = false;

  const header = document.getElementById("main-header");
  if (header) {
    header.style.display = "flex";
    header.classList.toggle("header--compact", !isLocal);
  }
  const loginBtn = document.getElementById("login-btn");
  const logoutBtn = document.getElementById("logout-btn");
  if (loginBtn) loginBtn.style.display = "none";
  if (logoutBtn) logoutBtn.style.display = isLocal ? "inline-block" : "none";

  if (sendGreeting) {
    sendQuery("hello");
  }
}

function logoutSession() {
  localStorage.removeItem("upyog_redis_phone");
  localStorage.removeItem("upyog_auth_token");
  localStorage.removeItem("upyog_user_info");
  sessionStorage.removeItem("upyog_active_session");
  window.location.reload();
}


function getActiveBaseUrl() {
  try {
    const params = new URLSearchParams(window.location.search);
    const customBaseUrl = params.get("base_url") || params.get("baseUrl");
    if (customBaseUrl) {
      sessionStorage.setItem("upyog_base_url", customBaseUrl);
      return customBaseUrl;
    }
    const envParam = (params.get("env") || "").toLowerCase().trim();
    if (envParam === "sandbox") {
      sessionStorage.setItem("upyog_base_url", "https://upyog-sandbox.niua.org");
      return "https://upyog-sandbox.niua.org";
    }
    if (envParam === "production" || envParam === "prod") {
      sessionStorage.setItem("upyog_base_url", "https://upyog.niua.org");
      return "https://upyog.niua.org";
    }
    if (envParam === "niuatt" || envParam === "test") {
      sessionStorage.setItem("upyog_base_url", "https://niuatt.niua.in");
      return "https://niuatt.niua.in";
    }
    if (envParam === "local" || envParam === "localhost") {
      sessionStorage.setItem("upyog_base_url", "http://localhost:8080");
      return "http://localhost:8080";
    }
  } catch (e) {
    // Ignore URL parameter parsing errors
  }

  let b = sessionStorage.getItem("upyog_base_url") || sessionStorage.getItem("upyog_parent_origin");
  if (b && (b.includes("localhost:8090") || b.includes("127.0.0.1:8090"))) {
    sessionStorage.removeItem("upyog_base_url");
    sessionStorage.removeItem("upyog_parent_origin");
    b = "";
  }
  if (!b) {
    const origin = window.location.origin;
    if (origin.includes("niuatt.niua.in")) b = "https://niuatt.niua.in";
    else if (origin.includes("upyog-sandbox.niua.org")) b = "https://upyog-sandbox.niua.org";
    else if (origin.includes("upyog.niua.org")) b = "https://upyog.niua.org";
    else if (document.referrer) {
      if (document.referrer.includes("niuatt.niua.in")) b = "https://niuatt.niua.in";
      else if (document.referrer.includes("upyog-sandbox.niua.org")) b = "https://upyog-sandbox.niua.org";
      else if (document.referrer.includes("upyog.niua.org")) b = "https://upyog.niua.org";
    }
  }
  return b || "";
}

function handleNiuattMessage(event) {
  if (!event.data || typeof event.data !== 'object') return;

  const isUpyogMessage = Boolean(
    event.data.RequestInfo ||
    event.data.requestInfo ||
    event.data.type === "INIT_DATA" ||
    event.data.type === "TOGGLE_MIC" ||
    event.data.action === "TOGGLE_MIC" ||
    (event.data.type === "KEY_EVENT" && (event.data.key === 'd' || event.data.key === 'D')) ||
    event.data.baseUrl ||
    event.data.base_url ||
    event.data.authToken ||
    event.data.userInfo
  );

  if (!isUpyogMessage) return;

  console.log('[UPYOG POST_MESSAGE] Received valid window postMessage', { data: event.data, origin: event.origin });

  // Store parent origin / base_url dynamically if from a valid web origin (excluding local bot server port)
  if (event.origin && (event.origin.startsWith("http://") || event.origin.startsWith("https://"))) {
    if (!event.origin.includes("localhost:8090") && !event.origin.includes("127.0.0.1:8090")) {
      sessionStorage.setItem("upyog_parent_origin", event.origin);
    }
  }
  const detectedUrl = event.data?.baseUrl || event.data?.RequestInfo?.baseUrl || event.data?.base_url || event.data?.RequestInfo?.base_url;
  if (detectedUrl && !detectedUrl.includes("localhost:8090") && !detectedUrl.includes("127.0.0.1:8090")) {
    sessionStorage.setItem("upyog_base_url", detectedUrl);
  }

  const payload = event.data?.RequestInfo || event.data?.requestInfo || event.data;
  if (payload && (payload.authToken || payload.userInfo || event.data?.type === "INIT_DATA")) {
    NIAUTT_REQUEST_INFO = event.data?.RequestInfo || payload;
    console.log('[UPYOG AUTH] Stored RequestInfo from parent page', NIAUTT_REQUEST_INFO);

    const token = payload.authToken || payload.token || event.data?.authToken;
    const user = payload.userInfo || payload.user || event.data?.userInfo || {};
    const mobile = user.mobileNumber || user.userName || event.data?.mobile || event.data?.phone;
    let cleanMobile = String(mobile || '').replace(/\D/g, '');
    if (cleanMobile.length > 10) cleanMobile = cleanMobile.slice(-10);

    if (token) {
      localStorage.setItem("upyog_auth_token", token);
      if (cleanMobile && cleanMobile.length === 10) {
        localStorage.setItem("upyog_redis_phone", cleanMobile);
      }
      if (user && Object.keys(user).length > 0) {
        localStorage.setItem("upyog_user_info", JSON.stringify(user));
      }

      closeLoginModal();

      let sessionId = sessionStorage.getItem("upyog_active_session");
      const phoneKey = cleanMobile || "user";
      if (!sessionId || !sessionId.includes(phoneKey)) {
        sessionId = `user_${phoneKey}_${Math.random().toString(36).substring(2, 9)}`;
        sessionStorage.setItem("upyog_active_session", sessionId);
      }
      activateUser(sessionId, false);
    }
  }

  if (event.data?.type === "TOGGLE_MIC" || event.data?.action === "TOGGLE_MIC" || (event.data?.type === "KEY_EVENT" && (event.data?.key === 'd' || event.data?.key === 'D'))) {
    console.log('[UPYOG POST_MESSAGE] Triggering session toggle from postMessage command');
    if (typeof handleSessionToggle === 'function') {
      handleSessionToggle();
    }
  }
}
window.addEventListener("message", handleNiuattMessage);

const getRequestInfo = () => {
  const info = { ...NIAUTT_REQUEST_INFO, msgId: `${Date.now()}|en_IN` };
  const activeBaseUrl = getActiveBaseUrl();
  if (activeBaseUrl) {
    info.baseUrl = activeBaseUrl;
  }
  const savedToken = localStorage.getItem("upyog_auth_token");
  if (savedToken) {
    info.authToken = savedToken;
  } else {
    const savedPhone = localStorage.getItem("upyog_redis_phone");
    if (savedPhone && savedPhone.length === 10 && /^\d+$/.test(savedPhone)) {
      info.authToken = savedPhone;
    }
  }
  return info;
};

// ============== STATE MACHINE ==============
function isDebugTimingEnabled() {
  try {
    return typeof localStorage !== 'undefined' && localStorage.getItem('upyog_debug') === '1';
  } catch (_) {
    return false;
  }
}

function setState(newState) {
  console.log('[UPYOG STATE] Transitioning state: ' + currentState + ' -> ' + newState);
  if (isDebugTimingEnabled() && (newState === States.SPEAKING || newState === States.LISTENING || newState === States.PAUSED_CHECK)) {
    console.log(`[BARGE] ${new Date().toISOString()} state change to ${newState}`);
  }
  currentState = newState;
  if (typeof updateBargeDebugBadge === 'function') {
    updateBargeDebugBadge({ state: newState });
  }
  const statusDot = document.getElementById('status-dot');
  const statusText = document.getElementById('status-text');
  const sendBtn = document.getElementById('send-text-btn');

  if (!statusDot || !statusText) return;

  if (newState === States.SPEAKING) {
    statusDot.className = 'status-dot speaking';
    statusDot.innerHTML = (typeof ICONS !== 'undefined' && ICONS.speakingWave) ? ICONS.speakingWave : '';
    if (sendBtn) {
      sendBtn.disabled = false;
      sendBtn.innerHTML = (typeof ICONS !== 'undefined' && ICONS.stop) ? ICONS.stop : '';
      sendBtn.title = 'Stop Voice & End Session';
      sendBtn.classList.add('stop-mode');
    }
    if (typeof showInterruptBtn === 'function') showInterruptBtn();
    if (typeof updateSessionBtnIcon === 'function') updateSessionBtnIcon(sessionActive);
  } else if (newState === States.PAUSED_CHECK) {
    statusDot.className = 'status-dot listening';
    statusDot.innerHTML = '';
    if (sendBtn) {
      sendBtn.disabled = false;
      sendBtn.innerHTML = (typeof ICONS !== 'undefined' && ICONS.stop) ? ICONS.stop : '';
      sendBtn.title = 'Hard Cancel & End Turn';
      sendBtn.classList.add('stop-mode');
    }
    if (typeof showInterruptBtn === 'function') showInterruptBtn();
    if (typeof updateSessionBtnIcon === 'function') updateSessionBtnIcon(sessionActive);
  } else if (newState === States.PROCESSING || newState === States.GENERATING_VOICE) {
    statusDot.className = 'status-dot processing';
    statusDot.innerHTML = '';
    if (sendBtn) {
      sendBtn.disabled = false;
      sendBtn.innerHTML = (typeof ICONS !== 'undefined' && ICONS.stop) ? ICONS.stop : '';
      sendBtn.title = 'Stop Voice & End Session';
      sendBtn.classList.add('stop-mode');
    }
    if (typeof hideInterruptBtn === 'function') hideInterruptBtn();
    if (typeof updateSessionBtnIcon === 'function') updateSessionBtnIcon(sessionActive);
  } else if (newState === States.LISTENING) {
    statusDot.className = 'status-dot listening';
    statusDot.innerHTML = '';
    if (sendBtn) {
      sendBtn.disabled = false;
      sendBtn.innerHTML = (typeof ICONS !== 'undefined' && ICONS.send) ? ICONS.send : '';
      sendBtn.title = 'Send message';
      sendBtn.classList.remove('stop-mode');
    }
    if (typeof hideInterruptBtn === 'function') hideInterruptBtn();
    if (typeof updateSessionBtnIcon === 'function') updateSessionBtnIcon(sessionActive);
    if (typeof startSessionInactivityTimer === 'function') startSessionInactivityTimer();
  } else {
    statusDot.className = 'status-dot ' + String(newState).toLowerCase();
    statusDot.innerHTML = '';
    if (sendBtn) {
      sendBtn.disabled = false;
      sendBtn.innerHTML = (typeof ICONS !== 'undefined' && ICONS.send) ? ICONS.send : '';
      sendBtn.title = 'Send message';
      sendBtn.classList.remove('stop-mode');
    }
    if (typeof hideInterruptBtn === 'function') hideInterruptBtn();
    if (typeof updateSessionBtnIcon === 'function') updateSessionBtnIcon(sessionActive);
    if (typeof clearSessionInactivityTimer === 'function') clearSessionInactivityTimer();
    if (typeof clearInterimDisplay === 'function') clearInterimDisplay();
  }

  statusText.innerText = (typeof STATE_LABELS !== 'undefined' && STATE_LABELS[newState]) ? STATE_LABELS[newState] : newState;
}

function toggleSettingsPanel() {
  if (typeof BARGE_IN_V2 !== 'undefined' && !BARGE_IN_V2.enabled) return;
  const settingsPanel = document.getElementById('settings-panel');
  if (settingsPanel) settingsPanel.classList.toggle('show');
}

function updateBargeSensitivity(e) {
  const val = parseFloat(e.target.value);
  if (typeof BARGE_IN_V2 !== 'undefined' && BARGE_IN_V2.enabled) {
    BARGE_IN_V2.vadThreshold = val;
    if (typeof bargeInController !== 'undefined' && bargeInController && bargeInController.config) {
      bargeInController.config.vadThreshold = val;
    }
  } else if (typeof bargeInThreshold !== 'undefined') {
    bargeInThreshold = val;
  }
  const sensitivityValue = document.getElementById('sensitivity-value');
  if (sensitivityValue) sensitivityValue.innerText = val.toFixed(2);
}

function syncLangPreference(e) {
  setSpeechLanguage(e.target.value);
}

function showTextInputBar(field) {
  const input = document.getElementById('text-input');
  if (input) {
    input.placeholder = (typeof FIELD_PLACEHOLDERS !== 'undefined' && FIELD_PLACEHOLDERS[field]) ? FIELD_PLACEHOLDERS[field] : ((typeof FIELD_PLACEHOLDERS !== 'undefined') ? FIELD_PLACEHOLDERS.default : 'Type your answer...');
    setTimeout(() => input.focus(), 500);
  }
}

function removeTextInputBar() {
  const input = document.getElementById('text-input');
  if (input) input.placeholder = 'Ask anything about UPYOG services...';
}

// ============== THINKING & VOICE CONVERSION INDICATOR ==============
let _thinkingPhaseLabel = 'Thinking...';

/**
 * Renders the current _thinkingPhaseLabel into #thinking-indicator using textContent.
 *
 * @returns {void}
 */
function _renderThinkingLabel() {
  const indicator = document.getElementById('thinking-indicator');
  if (!indicator) return;
  const textEl = indicator.querySelector('.thinking-text');
  if (!textEl) return;
  textEl.textContent = _thinkingPhaseLabel;
}

/**
 * Displays the animated thinking/voice-conversion indicator bubble in chat.
 *
 * @param {string} [label="Thinking..."] - Status text to display.
 * @returns {void}
 */
function showThinkingIndicator(label = 'Thinking...') {
  console.log('[UPYOG UI] Displaying Thinking indicator bubble:', label);
  removeThinkingIndicator();

  const chatContainer = document.getElementById('chat-container');
  if (!chatContainer) return;

  _thinkingPhaseLabel = label;

  const wrapper = document.createElement('div');
  wrapper.className = 'message-wrapper bot thinking-wrapper';
  wrapper.id = 'thinking-indicator';

  const bubble = document.createElement('div');
  bubble.className = 'message bot thinking-bubble';
  bubble.innerHTML = `
      <div class="typing-dots">
          <span></span>
          <span></span>
          <span></span>
      </div>
      <span class="thinking-text"></span>
  `;
  const textEl = bubble.querySelector('.thinking-text');
  if (textEl) textEl.textContent = label;

  wrapper.appendChild(bubble);
  chatContainer.appendChild(wrapper);
  chatContainer.scrollTop = chatContainer.scrollHeight;
}

/**
 * Updates the existing thinking indicator bubble text (e.g. to "Converting to voice...").
 *
 * @param {string} label - Updated status text.
 * @returns {void}
 */
function updateThinkingIndicator(label) {
  const indicator = document.getElementById('thinking-indicator');
  if (!indicator) {
    showThinkingIndicator(label || 'Converting to voice...');
    return;
  }
  _thinkingPhaseLabel = label || 'Converting to voice...';
  const bubble = indicator.querySelector('.thinking-bubble');
  if (bubble) {
    bubble.classList.toggle('voice-phase', _thinkingPhaseLabel.toLowerCase().includes('voice'));
  }
  _renderThinkingLabel();
}

/**
 * Removes the thinking/voice-conversion indicator bubble from the chat container.
 *
 * @returns {void}
 */
function removeThinkingIndicator() {
  const indicator = document.getElementById('thinking-indicator');
  if (indicator) {
    console.log('[UPYOG UI] Removing Thinking indicator bubble');
    indicator.remove();
  }
}

function disablePreviousInteractiveElements() {
  const chatContainer = document.getElementById('chat-container');
  if (!chatContainer) return;
  const wrappers = chatContainer.querySelectorAll('.message-wrapper.bot, .message-wrapper');
  wrappers.forEach(w => {
    w.querySelectorAll('button, input, select').forEach(el => {
      el.disabled = true;
      el.style.pointerEvents = 'none';
    });
    w.querySelectorAll('.choice-pill-container, .choice-dropdown-wrapper, .choice-hint, .number-hint, .date-input-container, .file-input-container, .ui-table-actions').forEach(el => {
      el.classList.add('disabled-history');
      el.style.display = 'none';
    });
  });
}

// ============== DOCUMENT PREVIEW & MODAL HELPERS ==============
let currentPreviewBlobUrl = null;

function dataURLtoBlob(dataurl) {
  if (!dataurl || typeof dataurl !== 'string') return null;
  if (!dataurl.startsWith('data:')) return null;
  try {
    const arr = dataurl.split(',');
    const mimeMatch = arr[0].match(/:(.*?);/);
    const mime = mimeMatch ? mimeMatch[1] : 'application/pdf';
    const bstr = atob(arr[1]);
    let n = bstr.length;
    const u8arr = new Uint8Array(n);
    while (n--) {
      u8arr[n] = bstr.charCodeAt(n);
    }
    return new Blob([u8arr], { type: mime });
  } catch (e) {
    console.error("Error creating blob from dataURL:", e);
    return null;
  }
}

function showToast(message) {
  let toast = document.getElementById('doc-toast');
  if (!toast) {
    toast = document.createElement('div');
    toast.id = 'doc-toast';
    toast.className = 'doc-toast';
    document.body.appendChild(toast);
  }
  toast.textContent = message;
  toast.classList.add('show');
  setTimeout(() => {
    toast.classList.remove('show');
  }, 2800);
}

function openDocPreviewModal(fileName, fileData) {
  let modal = document.getElementById('doc-preview-modal');
  if (!modal) return;

  const isPdf = (fileName || '').toLowerCase().endsWith('.pdf') || (fileData || '').startsWith('data:application/pdf');

  // Title
  const titleEl = document.getElementById('doc-preview-title');
  if (titleEl) {
    titleEl.textContent = fileName || '';
    titleEl.title = fileName || '';
  }

  // Body container (scrollable document viewer)
  const bodyEl = document.getElementById('doc-preview-modal-body');
  if (bodyEl) {
    bodyEl.innerHTML = '';

    if (currentPreviewBlobUrl) {
      try { URL.revokeObjectURL(currentPreviewBlobUrl); } catch (e) {}
      currentPreviewBlobUrl = null;
    }

    if (isPdf) {
      const blob = dataURLtoBlob(fileData);
      const url = blob ? URL.createObjectURL(blob) : fileData;
      currentPreviewBlobUrl = blob ? url : null;

      const iframe = document.createElement('iframe');
      iframe.className = 'doc-pdf-iframe';
      // Hide PDF toolbar so no blob ID or viewer bar is shown at top; fit page width and enable smooth scroll
      iframe.src = url + '#toolbar=0&navpanes=0&scrollbar=1&view=FitH';
      bodyEl.appendChild(iframe);
    } else {
      const scrollWrap = document.createElement('div');
      scrollWrap.className = 'doc-image-scroll-wrapper';
      const img = document.createElement('img');
      img.className = 'doc-full-image';
      img.src = fileData;
      img.alt = fileName || 'Uploaded Document';
      scrollWrap.appendChild(img);
      bodyEl.appendChild(scrollWrap);
    }
  }

  // Close button (cross sign ✕)
  const closeBtn = document.getElementById('doc-preview-close-btn');
  if (closeBtn) {
    closeBtn.onclick = closeDocPreviewModal;
  }

  // Backdrop click to close
  modal.onclick = function (e) {
    if (e.target === modal) {
      closeDocPreviewModal();
    }
  };

  modal.style.display = 'flex';
  requestAnimationFrame(() => {
    modal.classList.add('active');
  });

  window.addEventListener('keydown', handleEscCloseDocModal);
}

function handleEscCloseDocModal(e) {
  if (e.key === 'Escape') {
    closeDocPreviewModal();
  }
}

function closeDocPreviewModal() {
  const modal = document.getElementById('doc-preview-modal');
  if (!modal) return;
  window.removeEventListener('keydown', handleEscCloseDocModal);
  modal.classList.remove('active');
  setTimeout(() => {
    modal.style.display = 'none';
    const bodyEl = document.getElementById('doc-preview-modal-body');
    if (bodyEl) bodyEl.innerHTML = '';
    if (currentPreviewBlobUrl) {
      try { URL.revokeObjectURL(currentPreviewBlobUrl); } catch (e) {}
      currentPreviewBlobUrl = null;
    }
  }, 220);
}

function renderDocCardInMessage(container, fileName, fileData) {
  const isPdf = (fileName || '').toLowerCase().endsWith('.pdf') || (fileData || '').startsWith('data:application/pdf');
  const cardId = 'doc_' + Math.random().toString(36).substring(2, 9);

  const card = document.createElement('div');
  card.className = 'user-doc-card';
  card.id = cardId;

  // Thumbnail ("small pic type")
  const thumb = document.createElement('div');
  thumb.className = 'user-doc-thumb' + (isPdf ? ' is-pdf' : ' is-image');
  thumb.title = 'Click to preview document (80% window)';

  if (isPdf) {
    thumb.innerHTML = `
      <div class="user-doc-pdf-graphic">
        <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="#ef4444" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path>
          <polyline points="14 2 14 8 20 8"></polyline>
          <line x1="16" y1="13" x2="8" y2="13"></line>
          <line x1="16" y1="17" x2="8" y2="17"></line>
        </svg>
        <span class="pdf-tag">PDF</span>
      </div>
      <div class="thumb-hover-overlay">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>
      </div>
    `;
  } else {
    thumb.innerHTML = '';
    const img = document.createElement('img');
    img.className = 'user-doc-thumb-img';
    img.setAttribute('src', fileData || '');
    img.setAttribute('alt', fileName || '');
    const overlay = document.createElement('div');
    overlay.className = 'thumb-hover-overlay';
    overlay.innerHTML = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>';
    thumb.appendChild(img);
    thumb.appendChild(overlay);
  }

  // Info
  const info = document.createElement('div');
  info.className = 'user-doc-info';

  const title = document.createElement('div');
  title.className = 'user-doc-title';
  title.textContent = fileName;
  title.title = fileName;

  const meta = document.createElement('div');
  meta.className = 'user-doc-meta';
  meta.innerHTML = `
    <span class="user-doc-badge ${isPdf ? 'badge-pdf' : 'badge-img'}">${isPdf ? 'PDF' : 'IMAGE'}</span>
    <span class="user-doc-view-hint">Tap to preview</span>
  `;

  info.appendChild(title);
  info.appendChild(meta);

  // Actions (Preview button only - no delete)
  const actions = document.createElement('div');
  actions.className = 'user-doc-actions';

  const viewBtn = document.createElement('button');
  viewBtn.type = 'button';
  viewBtn.className = 'doc-action-btn view-btn';
  viewBtn.title = 'Preview document (80% window)';
  viewBtn.innerHTML = `
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
      <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path>
      <circle cx="12" cy="12" r="3"></circle>
    </svg>
  `;

  actions.appendChild(viewBtn);

  card.appendChild(thumb);
  card.appendChild(info);
  card.appendChild(actions);
  container.appendChild(card);

  const handleOpenPreview = (e) => {
    if (e) e.stopPropagation();
    openDocPreviewModal(fileName, fileData);
  };

  card.addEventListener('click', handleOpenPreview);
  thumb.addEventListener('click', handleOpenPreview);
  info.addEventListener('click', handleOpenPreview);
  viewBtn.addEventListener('click', handleOpenPreview);
}

function addUserMessage(text, fileData = null, fileName = null) {
  disablePreviousInteractiveElements();
  const hero = document.getElementById('hero-welcome');
  if (hero) hero.classList.add('hidden');

  const chatContainer = document.getElementById('chat-container');
  if (!chatContainer) return;

  const rowDiv = document.createElement('div');
  rowDiv.className = 'message-row user-row';
  const msgDiv = document.createElement('div');
  msgDiv.className = 'message user';

  if (fileData && fileName) {
    msgDiv.classList.add('has-doc-card');
    renderDocCardInMessage(msgDiv, fileName, fileData);
  } else {
    msgDiv.innerText = text;
  }

  const avatarDiv = document.createElement('div');
  avatarDiv.className = 'user-avatar';
  avatarDiv.innerHTML = (typeof ICONS !== 'undefined' && ICONS.avatar) ? ICONS.avatar : '';

  rowDiv.appendChild(msgDiv);
  rowDiv.appendChild(avatarDiv);
  chatContainer.appendChild(rowDiv);
  showThinkingIndicator();
  chatContainer.scrollTop = chatContainer.scrollHeight;
}

function formatMarkdown(text) {
  if (!text) return '';
  let str = String(text);

  // 1. Join orphaned heading hashes with next line
  str = str.replace(/(?:^|\n)#{1,6}\s*\n+\s*([^\n#]+)/g, '\n### $1');

  // 2. Code blocks
  str = str.replace(/```([\s\S]*?)```/g, '<pre class="code-block"><code>$1</code></pre>');
  // 3. Inline code
  str = str.replace(/`([^`]+)`/g, '<code class="inline-code">$1</code>');

  // 4. Headings
  str = str.replace(/(?:^|\n)#{4,6}\s*(.*?)(?=\n|$)/g, '<h4>$1</h4>');
  str = str.replace(/(?:^|\n)###\s*(.*?)(?=\n|$)/g, '<h3>$1</h3>');
  str = str.replace(/(?:^|\n)##\s*(.*?)(?=\n|$)/g, '<h3>$1</h3>');
  str = str.replace(/(?:^|\n)#\s*(.*?)(?=\n|$)/g, '<h3>$1</h3>');

  // 5. Remove leftover hashes
  str = str.replace(/(?:^|\n)#{1,6}\s*(?=\n|$)/g, '');

  // 6. Bold & Italic
  str = str.replace(/\*\*\*(.*?)\*\*\*/g, '<strong><em>$1</em></strong>');
  str = str.replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>');
  str = str.replace(/__(.*?)__/g, '<strong>$1</strong>');
  str = str.replace(/\*(.*?)\*/g, '<em>$1</em>');
  str = str.replace(/_([^_]+)_/g, '<em>$1</em>');

  // 7. Links
  str = str.replace(/\[([^\]]+)\]\((https?:\/\/[^\s\)]+)\)/g, '<a href="$2" target="_blank" rel="noopener noreferrer">$1</a>');

  // 8. List items
  str = str.replace(/(?:^|\n)\s*[-*+]\s+(.*?)(?=\n|$)/g, '<div class="list-item bullet">• $1</div>');
  str = str.replace(/(?:^|\n)\s*(\d+\.)\s+(.*?)(?=\n|$)/g, '<div class="list-item num"><strong>$1</strong> $2</div>');

  // 9. Line breaks
  str = str.replace(/\n\n+/g, '<br/><br/>');
  str = str.replace(/\n/g, '<br/>');

  // 10. Clean up redundant line breaks
  str = str.replace(/(<br\/>)+\s*(<h[1-6]>)/g, '$2');
  str = str.replace(/(<\/h[1-6]>)\s*(<br\/>)+/g, '$1');
  str = str.replace(/(<br\/>)+\s*(<div class="list-item)/g, '$2');
  str = str.replace(/(<\/div>)\s*(<br\/>)+(?=<div class="list-item)/g, '$1');

  return str.trim();
}

/**
 * Appends a formatted bot message bubble (with optional choice/date controls and
 * debug-gated timing metadata) to #chat-container.
 *
 * @param {string} text - Bot reply text (markdown supported).
 * @param {string|null} [mode] - Active conversation mode (e.g. "faq", "grievance_collecting").
 * @param {string|null} [inputType] - Optional UI input type ("choice", "date", "text").
 * @param {Array<string>} [options] - Optional choice options.
 * @param {string|null} [field] - Optional active form field name.
 * @param {string|null} [minDate] - Optional min date string for date pickers.
 * @param {{thinkSec?: string, ttsSec?: string}|null} [timingMeta=null] - Debug timing metadata.
 * @returns {void}
 */
function addBotMessage(text, mode, inputType, options, field, minDate, timingMeta = null) {
  removeThinkingIndicator();
  disablePreviousInteractiveElements();
  const hero = document.getElementById('hero-welcome');
  if (hero) hero.classList.add('hidden');
  if (mode !== 'grievance_collecting') removeTextInputBar();

  const chatContainer = document.getElementById('chat-container');
  if (!chatContainer) return;

  const wrapper = document.createElement('div');
  wrapper.className = 'message-wrapper bot';
  const bubble = document.createElement('div');
  bubble.className = 'message bot';
  if (mode === 'grievance_collecting') bubble.classList.add('grievance-collecting');
  bubble.innerHTML = formatMarkdown(text);
  // NOTE: Timing badge & indicator strings ("Response:", "Voice:", "Converting to voice...") are English-only debug/UI strings.
  // TODO(prod-readiness): Localize status and debug timing strings via i18n/config.
  if (isDebugTimingEnabled() && timingMeta && (timingMeta.thinkSec || timingMeta.ttsSec)) {
    const parts = [];
    if (timingMeta.thinkSec) parts.push(`Response: ${timingMeta.thinkSec}s`);
    if (timingMeta.ttsSec) parts.push(`Voice: ${timingMeta.ttsSec}s`);
    const metaDiv = document.createElement('div');
    metaDiv.className = 'bot-timing-meta';
    metaDiv.textContent = parts.join(' · ');
    bubble.appendChild(metaDiv);
  }
  wrapper.appendChild(bubble);
  // Expose bubble reference so two-phase /tts can attach Voice timing in debug mode after text renders
  window._lastBotBubble = bubble;

  if (inputType === 'choice' && options && options.length > 0) {
    if (options.length > 6) {
      const selectWrapper = document.createElement('div');
      selectWrapper.className = 'choice-dropdown-wrapper';
      const select = document.createElement('select');
      select.className = 'choice-select';
      const defaultOpt = document.createElement('option');
      defaultOpt.value = '';
      defaultOpt.textContent = '-- Select an option --';
      defaultOpt.disabled = true;
      defaultOpt.selected = true;
      select.appendChild(defaultOpt);
      options.forEach(opt => {
        const o = document.createElement('option');
        o.value = opt;
        o.textContent = opt;
        select.appendChild(o);
      });
      const confirmBtn = document.createElement('button');
      confirmBtn.textContent = 'Confirm';
      confirmBtn.className = 'choice-confirm-btn';
      confirmBtn.onclick = function handleConfirmSelection() {
        if (!select.value) return;
        select.disabled = true;
        confirmBtn.disabled = true;
        sendQuery(select.value);
      };
      selectWrapper.appendChild(select);
      selectWrapper.appendChild(confirmBtn);
      wrapper.appendChild(selectWrapper);
    } else {
      const btnContainer = document.createElement('div');
      btnContainer.className = 'choice-pill-container';
      options.forEach(opt => {
        const btn = document.createElement('button');
        btn.textContent = opt;
        btn.className = 'choice-pill-btn';
        btn.onclick = function handleChoiceBtnClick() {
          btnContainer.querySelectorAll('button').forEach(b => { b.disabled = true; });
          btn.classList.add('selected');
          sendQuery(opt);
        };
        btnContainer.appendChild(btn);
      });
      wrapper.appendChild(btnContainer);
    }
    const hint = document.createElement('div');
    hint.className = 'choice-hint';
    hint.textContent = (typeof HINT_MESSAGES !== 'undefined' && HINT_MESSAGES.speakChoice) ? HINT_MESSAGES.speakChoice : 'You can also speak your choice';
    wrapper.appendChild(hint);
  }

  if (inputType === 'checkbox' && options && options.length > 0) {
    const checkContainer = document.createElement('div');
    checkContainer.className = 'choice-dropdown-wrapper';
    checkContainer.style.display = 'flex';
    checkContainer.style.flexDirection = 'column';
    checkContainer.style.gap = '8px';
    checkContainer.style.alignItems = 'flex-start';
    checkContainer.style.background = 'rgba(255, 255, 255, 0.7)';
    checkContainer.style.padding = '12px';
    checkContainer.style.borderRadius = '16px';
    checkContainer.style.marginTop = '8px';

    options.forEach(opt => {
      const label = document.createElement('label');
      label.style.display = 'flex';
      label.style.alignItems = 'center';
      label.style.gap = '8px';
      label.style.cursor = 'pointer';

      const cb = document.createElement('input');
      cb.type = 'checkbox';
      cb.value = opt;

      label.appendChild(cb);
      label.appendChild(document.createTextNode(opt));
      checkContainer.appendChild(label);
    });

    const confirmBtn = document.createElement('button');
    confirmBtn.textContent = 'Submit';
    confirmBtn.className = 'choice-confirm-btn';
    confirmBtn.style.marginTop = '10px';
    confirmBtn.style.alignSelf = 'center';

    confirmBtn.onclick = function () {
      const selected = Array.from(checkContainer.querySelectorAll('input:checked')).map(cb => cb.value);
      if (selected.length === 0) return;
      checkContainer.querySelectorAll('input').forEach(cb => cb.disabled = true);
      confirmBtn.disabled = true;
      sendQuery(selected.join(', '));
    };

    checkContainer.appendChild(confirmBtn);
    wrapper.appendChild(checkContainer);
  }

  if (inputType === 'number') {
    const hint = document.createElement('div');
    hint.className = 'number-hint';
    hint.textContent = (typeof HINT_MESSAGES !== 'undefined' && HINT_MESSAGES.speakDigits) ? HINT_MESSAGES.speakDigits : 'Speak digits clearly, or type below';
    wrapper.appendChild(hint);
    showTextInputBar(field);
  }

  if (inputType === 'date') {
    const dateContainer = document.createElement('div');
    dateContainer.className = 'date-input-container';
    dateContainer.style.marginTop = '10px';
    const dateInput = document.createElement('input');
    dateInput.type = 'date';
    dateInput.className = 'native-date-input';
    dateInput.style.padding = '8px';
    dateInput.style.borderRadius = '8px';
    dateInput.style.border = '1px solid #ccc';
    dateInput.style.fontSize = '16px';
    dateInput.style.marginRight = '10px';

    const tomorrow = new Date();
    tomorrow.setDate(tomorrow.getDate() + 1);
    const tYear = tomorrow.getFullYear();
    const tMonth = String(tomorrow.getMonth() + 1).padStart(2, '0');
    const tDay = String(tomorrow.getDate()).padStart(2, '0');
    const tomorrowStr = `${tYear}-${tMonth}-${tDay}`;

    if (minDate && minDate > tomorrowStr) {
      dateInput.min = minDate;
      dateInput.value = minDate;
    } else {
      dateInput.min = tomorrowStr;
      dateInput.value = tomorrowStr;
    }

    const confirmBtn = document.createElement('button');
    confirmBtn.textContent = 'Confirm';
    confirmBtn.className = 'choice-confirm-btn';
    confirmBtn.onclick = function () {
      if (!dateInput.value) return;
      dateInput.disabled = true;
      confirmBtn.disabled = true;
      sendQuery(dateInput.value);
    };

    dateContainer.appendChild(dateInput);
    dateContainer.appendChild(confirmBtn);
    wrapper.appendChild(dateContainer);
  }

  if (inputType === 'file') {
    const fileContainer = document.createElement('div');
    fileContainer.className = 'file-input-container';
    fileContainer.style.marginTop = '10px';

    const fileInput = document.createElement('input');
    fileInput.type = 'file';
    fileInput.accept = 'image/*,application/pdf';
    fileInput.className = 'native-file-input';
    fileInput.style.display = 'none';

    const uploadBtn = document.createElement('button');
    uploadBtn.textContent = 'Choose File';
    uploadBtn.className = 'choice-confirm-btn';
    uploadBtn.style.marginRight = '10px';

    const fileLabel = document.createElement('span');
    fileLabel.textContent = 'No file chosen';
    fileLabel.style.fontSize = '14px';
    fileLabel.style.color = '#666';
    fileLabel.style.marginRight = '10px';

    const pendingChip = document.createElement('div');
    pendingChip.className = 'file-pending-preview-chip';
    pendingChip.style.display = 'none';

    uploadBtn.onclick = function () {
      fileInput.click();
    };

    let selectedFile = null;
    let selectedFileData = null;

    fileInput.onchange = function (e) {
      const file = e.target.files[0];
      if (file) {
        selectedFile = file;
        confirmBtn.disabled = false;
        fileLabel.style.display = 'none';

        const reader = new FileReader();
        reader.onload = function (evt) {
          selectedFileData = evt.target.result;
          const isPdf = file.name.toLowerCase().endsWith('.pdf') || (selectedFileData || '').startsWith('data:application/pdf');

          pendingChip.innerHTML = '';
          const openPrev = () => openDocPreviewModal(file.name, selectedFileData);

          const thumbEl = document.createElement('div');
          thumbEl.className = 'file-pending-thumb';
          thumbEl.title = 'Click to preview (80% window)';
          if (isPdf) {
            thumbEl.innerHTML = '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#ef4444" stroke-width="2"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline></svg>';
          } else {
            const img = document.createElement('img');
            img.setAttribute('src', selectedFileData || '');
            img.setAttribute('alt', 'preview');
            thumbEl.appendChild(img);
          }
          thumbEl.onclick = openPrev;

          const infoEl = document.createElement('div');
          infoEl.className = 'file-pending-info';
          infoEl.title = 'Click to preview (80% window)';
          const nameEl = document.createElement('div');
          nameEl.className = 'file-pending-name';
          nameEl.textContent = file.name;
          const subEl = document.createElement('div');
          subEl.className = 'file-pending-sub';
          subEl.textContent = `${isPdf ? 'PDF Document' : 'Image'} • Tap to preview (80%)`;
          infoEl.appendChild(nameEl);
          infoEl.appendChild(subEl);
          infoEl.onclick = openPrev;

          const removeBtn = document.createElement('button');
          removeBtn.type = 'button';
          removeBtn.className = 'file-pending-remove-btn';
          removeBtn.title = 'Remove selected file';
          removeBtn.textContent = '✕';

          pendingChip.appendChild(thumbEl);
          pendingChip.appendChild(infoEl);
          pendingChip.appendChild(removeBtn);
          pendingChip.style.display = 'flex';
          if (removeBtn) {
            removeBtn.onclick = function (ev) {
              ev.stopPropagation();
              selectedFile = null;
              selectedFileData = null;
              fileInput.value = '';
              pendingChip.style.display = 'none';
              fileLabel.style.display = 'inline';
              fileLabel.textContent = 'No file chosen';
              confirmBtn.disabled = true;
            };
          }
        };
        reader.readAsDataURL(file);
      }
    };

    const confirmBtn = document.createElement('button');
    confirmBtn.textContent = 'Upload & Confirm';
    confirmBtn.className = 'choice-confirm-btn';
    confirmBtn.disabled = true;

    confirmBtn.onclick = function () {
      if (!selectedFile) return;
      fileInput.disabled = true;
      uploadBtn.disabled = true;
      confirmBtn.disabled = true;
      pendingChip.style.display = 'none';

      if (selectedFileData) {
        sendQuery('', selectedFile.name, selectedFileData);
      } else {
        const reader = new FileReader();
        reader.onload = function (evt) {
          sendQuery('', selectedFile.name, evt.target.result);
        };
        reader.readAsDataURL(selectedFile);
      }
    };

    fileContainer.appendChild(fileInput);
    fileContainer.appendChild(uploadBtn);
    fileContainer.appendChild(fileLabel);
    fileContainer.appendChild(pendingChip);
    fileContainer.appendChild(confirmBtn);
    wrapper.appendChild(fileContainer);
  }

  if (inputType === 'slot_table' && options && options.length > 0) {
    const now = new Date();
    const year = now.getFullYear();
    const month = String(now.getMonth() + 1).padStart(2, '0');
    const day = String(now.getDate()).padStart(2, '0');
    const todayStr = `${year}-${month}-${day}`;

    const validSlots = options.filter(opt => opt && opt.date && String(opt.date).trim() > todayStr);
    if (validSlots.length > 0) {
      const tableContainer = document.createElement('div');
      tableContainer.className = 'ui-table-wrapper';
      const table = document.createElement('table');
      table.className = 'ui-table';
      table.innerHTML = `
        <thead>
          <tr>
            <th>Select</th>
            <th>Ad Type</th>
            <th>Face Area</th>
            <th>Night Light</th>
            <th>Booking Date</th>
            <th>Status</th>
          </tr>
        </thead>
        <tbody>
        </tbody>
      `;
      const tbody = table.querySelector('tbody');
      validSlots.forEach(opt => {
        const tr = document.createElement('tr');
        tr.innerHTML = `
          <td><input type="checkbox" value='${JSON.stringify(opt)}' class="slot-checkbox"></td>
          <td>${opt.type || ''}</td>
          <td>${opt.area || ''}</td>
          <td>${opt.light || ''}</td>
          <td>${opt.date || ''}</td>
          <td><span class="status-badge available">${opt.status || 'Available'}</span></td>
        `;
        tbody.appendChild(tr);
      });
      const btnContainer = document.createElement('div');
      btnContainer.className = 'ui-table-actions';
      const addBtn = document.createElement('button');
      addBtn.className = 'ui-button primary';
      addBtn.textContent = 'Add to Cart';
      addBtn.onclick = () => {
        const selected = Array.from(table.querySelectorAll('.slot-checkbox:checked')).map(cb => JSON.parse(cb.value));
        if (selected.length === 0) return;
        table.querySelectorAll('input').forEach(cb => cb.disabled = true);
        addBtn.disabled = true;
        sendQuery(JSON.stringify(selected), null, null, `Selected ${selected.length} slot(s)`);
      };
      tableContainer.appendChild(table);
      btnContainer.appendChild(addBtn);
      tableContainer.appendChild(btnContainer);
      wrapper.appendChild(tableContainer);
    }
  }

  if ((inputType === 'booking_history' || inputType === 'complaint_history') && options && options.length > 0) {
    const listContainer = document.createElement('div');
    listContainer.className = 'ui-card-list';
    options.forEach(opt => {
      const card = document.createElement('div');
      card.className = 'ui-card';
      const isComplaint = (inputType === 'complaint_history');
      const idLabel = isComplaint ? "Complaint No." : "Booking No.";
      const idVal = opt.serviceRequestId || opt.bookingNo || 'N/A';
      const typeLabel = isComplaint ? "Complaint Type" : "Applicant Name";
      const typeVal = opt.serviceCode || (opt.applicantDetail && opt.applicantDetail.applicantName) || opt.name || 'N/A';
      const dateLabel = isComplaint ? "Date Registered" : "Booking Date";
      let dateVal = opt.filed_on || opt.bookingDate || 'N/A';
      // Keep the filing date for complaints and show the full slot range for multi-day bookings.
      if (!isComplaint && opt.startDate && opt.endDate && opt.startDate !== opt.endDate) {
        dateVal = `${opt.startDate} - ${opt.endDate}`;
      }
      const statusVal = opt.applicationStatus || opt.status || 'N/A';

      card.innerHTML = `
        <div class="ui-card-header">
          <strong>${idLabel}</strong>
          <span>${idVal}</span>
        </div>
        <div class="ui-card-body">
          <div class="ui-card-row">
            <span class="label">${typeLabel}</span>
            <span class="value">${typeVal}</span>
          </div>
          <div class="ui-card-row">
            <span class="label">${dateLabel}</span>
            <span class="value">${dateVal}</span>
          </div>
          <div class="ui-card-row">
            <span class="label">Status</span>
            <span class="value">${statusVal}</span>
          </div>
        </div>
      `;
      listContainer.appendChild(card);
    });
    wrapper.appendChild(listContainer);
  }

  if (inputType === 'applicant_form' && options) {
    const formContainer = document.createElement('div');
    formContainer.className = 'ui-applicant-form';
    formContainer.innerHTML = `
      <div class="ui-cart-summary">
        <h3>Cart Details</h3>
        <div class="cart-total">Total Booking Amount: <span>${options.cartAmount || '0'} INR</span></div>
      </div>
      <div class="ui-form-body">
        <h3>Applicant Personal Details</h3>
        <div class="ui-form-group">
          <label>Applicant Name <span class="required">*</span></label>
          <input type="text" id="app-name" placeholder="Enter full name">
        </div>
        <div class="ui-form-group">
          <label>Mobile Number <span class="required">*</span></label>
          <input type="text" id="app-mobile" placeholder="+91" value="${localStorage.getItem('upyog_redis_phone') || ''}">
        </div>
        <div class="ui-form-group">
          <label>Email ID <span class="required">*</span></label>
          <input type="email" id="app-email" placeholder="example@gmail.com">
        </div>
        <button class="ui-button primary w-100" id="app-submit">Next</button>
      </div>
    `;
    wrapper.appendChild(formContainer);
    setTimeout(() => {
      const submitBtn = formContainer.querySelector('#app-submit');
      if (submitBtn) {
        submitBtn.onclick = () => {
          const name = formContainer.querySelector('#app-name').value;
          const mobile = formContainer.querySelector('#app-mobile').value;
          const email = formContainer.querySelector('#app-email').value;
          if (!name || !mobile || !email) {
            alert('Please fill all required fields');
            return;
          }
          formContainer.querySelectorAll('input').forEach(i => i.disabled = true);
          submitBtn.disabled = true;
          sendQuery(JSON.stringify({ name, mobile, email }), null, null, "Submitted applicant details");
        };
      }
    }, 100);
  }

  if (inputType === 'text') showTextInputBar(field);
  chatContainer.appendChild(wrapper);
  chatContainer.scrollTop = chatContainer.scrollHeight;
}

// ============== SEND QUERY ==============
/**
 * Sends a user query or document upload to /chat, renders the bot response,
 * and awaits two-phase streaming TTS playback from /tts.
 *
 * @param {string} transcript - User query text (or empty when file_name is provided).
 * @param {string|null} [file_name=null] - Uploaded document file name, if any.
 * @param {string|null} [file_data=null] - Base64/data-URL payload of the uploaded document.
 * @param {string|null} [display_text=null] - Optional user-bubble override text.
 * @returns {Promise<void>} Resolves when /chat and any streaming TTS playback complete or are cancelled.
 */
async function sendQuery(transcript, file_name = null, file_data = null, display_text = null) {
  const activeSessionId = ensureSessionId();
  if ((!String(transcript || '').trim() && !file_name) || !activeSessionId) return;
  // Option buttons can submit a new turn while the previous reply is still playing.
  if (typeof stopPreviousReply === 'function') stopPreviousReply();
  if (typeof destroyRecognition === 'function') destroyRecognition();
  setState(States.PROCESSING);
  if (typeof clearInterimDisplay === 'function') clearInterimDisplay();
  if (currentFetch) { currentFetch.abort(); currentFetch = null; }
  if (file_name && file_data) {
    addUserMessage(`[Uploaded Document: ${file_name}]`, file_data, file_name);
  } else if (file_name) {
    addUserMessage(`[Uploaded Document: ${file_name}]`);
  } else {
    addUserMessage(display_text || transcript);
  }
  // One controller owns both requests. A cancelled turn cannot reset its successor.
  const turn = new AbortController();
  currentFetch = turn;
  /**
   * Returns true while this turn remains the active request and has not been aborted.
   *
   * @returns {boolean}
   */
  const isCurrent = () => currentFetch === turn && !turn.signal.aborted;
  const thinkStart = performance.now();

  try {
    const activeBaseUrl = getActiveBaseUrl();
    const response = await fetch(`${API_URL}/chat`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...(activeBaseUrl ? { 'X-UPYOG-Base-Url': activeBaseUrl } : {})
      },
      body: JSON.stringify({
        RequestInfo: getRequestInfo(),
        query: transcript || '',
        session_id: activeSessionId,
        auth_token: localStorage.getItem("upyog_auth_token"),
        file_name: file_name,
        file_data: file_data,
        base_url: activeBaseUrl || undefined,
        skip_tts: true
      }),
      signal: turn.signal
    });

    const data = await response.json();
    const thinkSec = ((performance.now() - thinkStart) / 1000).toFixed(1);
    if (!isCurrent()) return;

    if (data.stopped || (!sessionActive && currentState === States.IDLE)) {
      removeThinkingIndicator();
      if (sessionActive) {
        setState(States.LISTENING);
        if (typeof onTurnComplete === 'function') onTurnComplete();
      } else {
        setState(States.IDLE);
      }
      return;
    }

    const inputArea = document.querySelector('.input-area');
    if (inputArea) {
      const isGrievance = data.mode === 'grievance' || data.mode === 'grievance_collecting' || data.mode === 'grievance_offered';
      inputArea.classList.toggle('input-area--grievance', isGrievance);
    }

    const isBargeV2 = (typeof BARGE_IN_V2 !== 'undefined' && BARGE_IN_V2.enabled);
    const detectedLang = data.lang || 'en';
    lastDetectedLang = detectedLang;
    console.info('[UPYOG LANG] Detected lang for turn:', detectedLang);
    if (typeof recognition !== 'undefined' && recognition) {
      recognition.lang = getSpeechRecognitionLang();
    }

    /**
     * Appends Voice synthesis latency to the active bot bubble when debug timing is enabled.
     *
     * @param {string|null} ttsSec - Elapsed seconds string (e.g. "0.5").
     * @returns {void}
     */
    const _attachVoiceTimingIfDebug = (ttsSec) => {
      if (!isDebugTimingEnabled() || !ttsSec || !window._lastBotBubble) return;
      let metaDiv = window._lastBotBubble.querySelector('.bot-timing-meta');
      if (!metaDiv) {
        metaDiv = document.createElement('div');
        metaDiv.className = 'bot-timing-meta';
        window._lastBotBubble.appendChild(metaDiv);
      }
      metaDiv.textContent = metaDiv.textContent ? `${metaDiv.textContent} · Voice: ${ttsSec}s` : `Voice: ${ttsSec}s`;
    };

    /**
     * Cleans up the thinking indicator and returns the UI to LISTENING (if active) or IDLE.
     *
     * @returns {void}
     */
    const _finishSilentTurn = () => {
      removeThinkingIndicator();
      if (sessionActive) {
        setState(States.LISTENING);
        if (typeof onTurnComplete === 'function') onTurnComplete();
      } else {
        setState(States.IDLE);
      }
    };

    // Two-phase streaming TTS: render bot text first, then stream sentence-level audio chunks
    // from /tts into AudioQueue so playback begins on the very first sentence packet.
    // NOTE: "Converting to voice..." is currently an English UI string.
    // TODO(prod-readiness): Localize "Converting to voice..." via i18n/config for Hindi sessions.
    /**
     * Requests streaming sentence-level /tts for the rendered bot reply and starts
     * AudioQueue playback as soon as the first sentence packet arrives.
     *
     * @param {string} textToSpeak - Reply text to synthesize.
     * @param {string} langCode - Target language code ("en" or "hi").
     * @returns {Promise<void>}
     */
    const streamAndPlayTts = async (textToSpeak, langCode) => {
      if (Array.isArray(data.audio_chunks) && data.audio_chunks.length > 0 && typeof playAudioChunks === 'function') {
        await playAudioChunks(data.audio_chunks);
        return;
      }
      if (data.audio && typeof playAudio === 'function') {
        await playAudio(data.audio);
        return;
      }
      if (!textToSpeak || !String(textToSpeak).trim()) {
        _finishSilentTurn();
        return;
      }

      setState(States.GENERATING_VOICE);
      updateThinkingIndicator('Converting to voice...');
      const canStreamQueue = (
        typeof beginStreamingAudioPlayback === 'function' &&
        typeof pushStreamingAudioChunk === 'function' &&
        typeof endStreamingAudioPlayback === 'function'
      );
      console.info(`[UPYOG TTS] Requesting /tts (lang=${langCode}, stream=${canStreamQueue}, bargeV2=${isBargeV2}, session=${activeSessionId})`);

      const ttsStart = performance.now();

      let startedPlayback = false;
      let playbackPromise = null;
      let stoppedByServer = false;
      let chunkCount = 0;

      /**
       * Parses a single NDJSON event line from the /tts stream and routes audio chunks or errors.
       *
       * @param {string} rawLine - Single newline-delimited JSON line.
       * @returns {void}
       */
      const handleStreamLine = (rawLine) => {
        if (!isCurrent()) return;
        const trimmed = rawLine.trim();
        if (!trimmed) return;
        let msg = null;
        try {
          msg = JSON.parse(trimmed);
        } catch (parseErr) {
          console.warn('[UPYOG TTS] Ignoring malformed stream line:', parseErr);
          return;
        }
        if (msg.event === 'stopped' || msg.stopped) {
          stoppedByServer = true;
          return;
        }
        if (msg.event === 'partial') {
          console.warn(`[UPYOG TTS] Partial synthesis: emitted=${msg.emitted_chunks}, failed=${msg.failed_chunks}`);
          const partialMsg = (typeof getLocalizedAudioMessage === 'function')
            ? getLocalizedAudioMessage('partialVoiceNotice', langCode === 'hi' ? 'hi' : 'en')
            : '';
          if (partialMsg && typeof showToast === 'function') showToast(partialMsg);
          return;
        }
        if (msg.event === 'done') {
          const totalSec = msg.tts_ms != null ? (msg.tts_ms / 1000).toFixed(1) : ((performance.now() - ttsStart) / 1000).toFixed(1);
          console.info(`[UPYOG TTS] Stream completed in ${totalSec}s (chunks=${msg.total_chunks ?? chunkCount})`);
          return;
        }
        if (msg.event === 'error') {
          console.warn('[UPYOG TTS] Stream reported error:', msg.error);
          if (chunkCount === 0) {
            const errNotice = (typeof getLocalizedAudioMessage === 'function')
              ? getLocalizedAudioMessage('ttsFailedNotice', langCode === 'hi' ? 'hi' : 'en')
              : '';
            if (errNotice && typeof showToast === 'function') showToast(errNotice);
          }
          return;
        }
        if (msg.audio_base64) {
          chunkCount += 1;
          if (!startedPlayback) {
            startedPlayback = true;
            const firstChunkSec = ((performance.now() - ttsStart) / 1000).toFixed(1);
            console.info(`[UPYOG TTS] First sentence packet ready in ${firstChunkSec}s — starting queue playback`);
            _attachVoiceTimingIfDebug(firstChunkSec);
            playbackPromise = beginStreamingAudioPlayback();
          }
          pushStreamingAudioChunk(msg);
        }
      };

      try {
        const ttsResp = await fetch(`${API_URL}/tts`, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json'
          },
          body: JSON.stringify({
            text: textToSpeak,
            lang: langCode,
            session_id: activeSessionId,
            chunked: true,
            stream: canStreamQueue
          }),
          signal: turn.signal
        });
        if (!ttsResp.ok) {
          throw new Error(`TTS HTTP ${ttsResp.status}`);
        }
        if (!isCurrent()) return;

        const contentType = (ttsResp.headers.get('content-type') || '').toLowerCase();
        if (canStreamQueue && contentType.includes('ndjson') && ttsResp.body && typeof ttsResp.body.getReader === 'function') {
          const reader = ttsResp.body.getReader();
          const decoder = new TextDecoder();
          let lineBuffer = '';
          try {
            while (true) {
              const { value, done } = await reader.read();
              if (!isCurrent()) {
                try { await reader.cancel(); } catch (_) { }
                return;
              }
              if (done) {
                lineBuffer += decoder.decode();
                if (lineBuffer.trim()) handleStreamLine(lineBuffer);
                break;
              }
              lineBuffer += decoder.decode(value, { stream: true });
              let nlIdx;
              while ((nlIdx = lineBuffer.indexOf('\n')) !== -1) {
                const line = lineBuffer.slice(0, nlIdx);
                lineBuffer = lineBuffer.slice(nlIdx + 1);
                handleStreamLine(line);
                if (stoppedByServer || !isCurrent()) break;
              }
              if (stoppedByServer || !isCurrent()) {
                try { await reader.cancel(); } catch (_) { }
                break;
              }
            }
          } finally {
            if (startedPlayback && isCurrent()) endStreamingAudioPlayback();
          }

          if (!isCurrent()) return;
          if (stoppedByServer) {
            if (startedPlayback && typeof activeAudioQueue !== 'undefined') {
              activeAudioQueue.clear();
            }
            _finishSilentTurn();
            return;
          }
          if (startedPlayback && playbackPromise) {
            await playbackPromise;
            return;
          }
          _finishSilentTurn();
          return;
        }

        // JSON fallback path (e.g. empty/stopped fast-path or non-streaming response)
        const ttsData = await ttsResp.json();
        if (!isCurrent()) return;
        const ttsSec = ((performance.now() - ttsStart) / 1000).toFixed(1);
        _attachVoiceTimingIfDebug(ttsSec);
        console.info(`[UPYOG TTS] /tts completed in ${ttsSec}s (chunks=${Array.isArray(ttsData.audio_chunks) ? ttsData.audio_chunks.length : 0}, hasAudio=${Boolean(ttsData.audio)}, stopped=${Boolean(ttsData.stopped)})`);

        if (ttsData.stopped) {
          _finishSilentTurn();
        } else if (Array.isArray(ttsData.audio_chunks) && ttsData.audio_chunks.length > 0 && typeof playAudioChunks === 'function') {
          await playAudioChunks(ttsData.audio_chunks);
        } else if (ttsData.audio && typeof playAudio === 'function') {
          await playAudio(ttsData.audio);
        } else {
          _finishSilentTurn();
        }
      } catch (ttsErr) {
        if (startedPlayback && isCurrent()) endStreamingAudioPlayback();
        if (!isCurrent() || (ttsErr && ttsErr.name === 'AbortError')) {
          // Interrupt / Stop / newer query already handled cleanup & state transition
          return;
        }
        console.warn('[UPYOG TTS] Streaming TTS request failed (continuing with text):', ttsErr);
        if (startedPlayback && playbackPromise) {
          await playbackPromise;
        } else {
          _finishSilentTurn();
        }
      }
    };

    if (data.error) {
      let errContent = data.response;
      if (!errContent) {
        const errLower = String(data.error).toLowerCase();
        if (errLower.includes('token') || errLower.includes('rate_limit') || errLower.includes('429')) {
          errContent = "The AI assistant has temporarily reached its token limit. Please wait a moment and try again with a shorter message.";
        } else if (errLower.includes('401') || errLower.includes('unauthorized') || errLower.includes('session') || errLower.includes('auth')) {
          errContent = "Your login session has expired. Please log in again using the Login button to continue.";
        } else {
          errContent = "I am currently unable to process your request. Please try again in a few moments.";
        }
      }
      addBotMessage(errContent, 'error', null, null, null, null, { thinkSec, ttsSec: null });
      await streamAndPlayTts(errContent, detectedLang);
      return;
    }

    const timingMeta = { thinkSec, ttsSec: null };
    if (data.messages && Array.isArray(data.messages) && data.messages.length > 1) {
      data.messages.forEach((msg, idx) => {
        const isLast = (idx === data.messages.length - 1);
        addBotMessage(
          msg,
          data.mode,
          isLast ? data.input_type : 'text',
          isLast ? data.options : [],
          data.field,
          data.min_date,
          isLast ? timingMeta : null
        );
      });
    } else {
      addBotMessage(data.response, data.mode, data.input_type, data.options, data.field, data.min_date, timingMeta);
    }

    await streamAndPlayTts(data.response, detectedLang);

  } catch (error) {
    if (!isCurrent()) return;
    console.error("[UPYOG CHAT] Failed to process reply", error);
    if (typeof bargeInController !== 'undefined' && bargeInController) bargeInController.stopMonitoring();
    if (typeof activeAudioQueue !== 'undefined') activeAudioQueue.clear();
    if (error.name !== 'AbortError') {
      addBotMessage("I am unable to reach the server at the moment. Please check your internet connection and try again.", null, null, null, null);
    }
    removeThinkingIndicator();
    if (sessionActive) {
      setState(States.LISTENING);
      if (typeof onTurnComplete === 'function') onTurnComplete();
    } else {
      setState(States.IDLE);
    }
  } finally {
    if (currentFetch === turn) currentFetch = null;
  }
}

function handleTextSubmit() {
  if (currentState === States.SPEAKING || currentState === States.PROCESSING || currentState === States.GENERATING_VOICE || currentState === States.PAUSED_CHECK) return;
  const textInput = document.getElementById('text-input');
  if (!textInput) return;
  const text = textInput.value.trim();
  if (!text) return;
  sendQuery(text);
  textInput.value = '';
}

function handleSendBtnClick() {
  if (currentState === States.SPEAKING || currentState === States.PROCESSING || currentState === States.GENERATING_VOICE || currentState === States.PAUSED_CHECK) {
    if (typeof handleStopVoiceClick === 'function') handleStopVoiceClick();
  } else {
    handleTextSubmit();
  }
}

function handleKeydown(e) {
  if ((e.ctrlKey || e.metaKey) && (e.key === 'd' || e.key === 'D' || e.code === 'KeyD')) {
    e.preventDefault();
    e.stopPropagation();
    if (typeof handleSessionToggle === 'function') handleSessionToggle();
  }
}
window.addEventListener('keydown', handleKeydown, true);
document.addEventListener('keydown', handleKeydown, true);

function autoFocusChatbot() {
  try {
    window.focus();
    const input = document.getElementById('text-input');
    if (input && document.activeElement !== input) {
      input.focus();
    }
  } catch (e) { }
}

window.addEventListener('load', autoFocusChatbot);
document.addEventListener('DOMContentLoaded', autoFocusChatbot);
window.addEventListener('mouseenter', autoFocusChatbot);
document.addEventListener('mousemove', autoFocusChatbot, { once: true });

function saveChatHistory() {
  const chatContainer = document.getElementById("chat-container");
  if (chatContainer) {
    localStorage.setItem("upyogChatHistory", chatContainer.innerHTML);
  }
}

// ============== INITIALIZATION RUNNER ==============
function initializeChatApp() {
  const urlParams = new URLSearchParams(window.location.search);
  const urlToken = urlParams.get("token") || urlParams.get("authToken") || urlParams.get("auth_token");
  const urlPhone = urlParams.get("phone") || urlParams.get("mobile") || urlParams.get("mobileNumber");
  if (urlToken && urlPhone && urlPhone.length === 10 && /^\d+$/.test(urlPhone)) {
    localStorage.setItem("upyog_auth_token", urlToken);
    localStorage.setItem("upyog_redis_phone", urlPhone);
  }

  const savedPhone = localStorage.getItem("upyog_redis_phone");
  const savedToken = localStorage.getItem("upyog_auth_token");
  const loginBtn = document.getElementById("login-btn");
  const logoutBtn = document.getElementById("logout-btn");
  const header = document.getElementById("main-header");
  if (header) {
    header.style.display = "flex";
    header.classList.toggle("header--compact", !isLocal);
  }

  closeLoginModal();

  if (savedPhone && savedToken && savedPhone.length === 10 && /^\d+$/.test(savedPhone)) {
    if (loginBtn) loginBtn.style.display = "none";
    if (logoutBtn) logoutBtn.style.display = isLocal ? "inline-block" : "none";
    let sessionId = sessionStorage.getItem("upyog_active_session");
    if (!sessionId || !sessionId.includes(savedPhone)) {
      sessionId = `user_${savedPhone}_${Math.random().toString(36).substring(2, 9)}`;
      sessionStorage.setItem("upyog_active_session", sessionId);
    }
    activateUser(sessionId, false);
  } else {
    if (loginBtn) loginBtn.style.display = isLocal ? "inline-block" : "none";
    if (logoutBtn) logoutBtn.style.display = "none";
    let sessionId = sessionStorage.getItem("upyog_active_session");
    if (!sessionId || !sessionId.startsWith("guest_")) {
      sessionId = `guest_${Math.random().toString(36).substring(2, 9)}`;
      sessionStorage.setItem("upyog_active_session", sessionId);
    }
    activateGuest(sessionId);
  }

// Syncs top-bar Hands-Free toggle, #lang-toggle visibility, and sensitivity slider with BARGE_IN_V2.enabled
/**
 * Syncs the top-bar Hands-Free toggle, #lang-toggle controls, and sensitivity slider
 * with BARGE_IN_V2.enabled.
 *
 * @returns {void}
 */
function syncBargeInV2Ui() {
  const isEnabled = (typeof BARGE_IN_V2 !== 'undefined' && Boolean(BARGE_IN_V2.enabled));

  const bargeBtn = document.getElementById('barge-toggle-btn');
  if (bargeBtn) {
    bargeBtn.classList.toggle('active', isEnabled);
    bargeBtn.setAttribute('aria-pressed', String(isEnabled));
    const labelEl = bargeBtn.querySelector('.barge-toggle-label');
    if (labelEl) {
      labelEl.textContent = isEnabled ? 'Hands-Free: ON' : 'Hands-Free: OFF';
    }
  }

  // Language buttons (English / हिन्दी selector in top bar) — kept visible in both modes so user can switch language
  const langToggleEl = document.getElementById('lang-toggle');
  if (langToggleEl) {
    langToggleEl.style.display = '';
  }
  setSpeechLanguage(currentLang);
  document.querySelectorAll('.lang-btn').forEach(btn => {
    if (!btn.dataset.bound) {
      btn.dataset.bound = "true";
      btn.addEventListener('click', function handleLangBtnClick() {
        setSpeechLanguage(btn.dataset.lang);
      });
    }
  });

  const bargeSensitivity = document.getElementById('barge-sensitivity');
  const settingsPanel = document.getElementById('settings-panel');
  const sensitivityValue = document.getElementById('sensitivity-value');
  if (isEnabled) {
    if (bargeSensitivity) {
      bargeSensitivity.min = '0.3';
      bargeSensitivity.max = '0.9';
      bargeSensitivity.step = '0.05';
      bargeSensitivity.value = String(BARGE_IN_V2.vadThreshold);
      if (sensitivityValue) sensitivityValue.innerText = BARGE_IN_V2.vadThreshold.toFixed(2);
    }
  } else if (settingsPanel) {
    settingsPanel.style.display = 'none';
  }
}

/**
 * Toggles Hands-Free (Barge-In v2) mode ON or OFF, stops any active voice session
 * cleanly, persists the preference in localStorage, and syncs the top-bar UI.
 *
 * @param {boolean} enabled - True to enable Hands-Free mode; false for language-button mode.
 * @returns {void}
 */
function setBargeInV2Enabled(enabled) {
  if (typeof BARGE_IN_V2 === 'undefined') return;
  const nextVal = Boolean(enabled);
  if (BARGE_IN_V2.enabled === nextVal) {
    syncBargeInV2Ui();
    return;
  }

  if (typeof sessionActive !== 'undefined' && sessionActive && typeof handleStopVoiceClick === 'function') {
    handleStopVoiceClick();
  } else {
    if (typeof bargeInController !== 'undefined' && bargeInController) bargeInController.stopMonitoring();
    if (typeof activeAudioQueue !== 'undefined') activeAudioQueue.clear();
  }

  BARGE_IN_V2.enabled = nextVal;
  try {
    localStorage.setItem('upyog_barge_in_v2_enabled', String(nextVal));
  } catch (_) {}

  console.info('[UPYOG MODE] Barge-In v2 toggled:', nextVal ? 'ON' : 'OFF');
  syncBargeInV2Ui();
}

  const bargeToggleBtn = document.getElementById('barge-toggle-btn');
  if (bargeToggleBtn && !bargeToggleBtn.dataset.bound) {
    bargeToggleBtn.dataset.bound = "true";
    bargeToggleBtn.addEventListener('click', function handleBargeToggleClick() {
      const currentVal = (typeof BARGE_IN_V2 !== 'undefined' && Boolean(BARGE_IN_V2.enabled));
      setBargeInV2Enabled(!currentVal);
    });
  }

  syncBargeInV2Ui();

  const settingsToggle = document.getElementById('settings-toggle');
  if (settingsToggle) settingsToggle.addEventListener('click', toggleSettingsPanel);

  const bargeSensitivity = document.getElementById('barge-sensitivity');
  if (bargeSensitivity && !bargeSensitivity.dataset.bound) {
    bargeSensitivity.dataset.bound = "true";
    bargeSensitivity.addEventListener('input', updateBargeSensitivity);
  }

  const langPreference = document.getElementById('lang-preference');
  if (langPreference) langPreference.addEventListener('change', syncLangPreference);

  const sendTextBtn = document.getElementById('send-text-btn');
  const textInput = document.getElementById('text-input');

  if (sendTextBtn && !sendTextBtn.dataset.bound) {
    sendTextBtn.dataset.bound = "true";
    sendTextBtn.addEventListener('click', handleSendBtnClick);
  }
  if (textInput && !textInput.dataset.bound) {
    textInput.dataset.bound = "true";
    textInput.addEventListener('keypress', (e) => { if (e.key === 'Enter') handleTextSubmit(); });
  }
}

// Helper to execute callback when DOM is ready (or immediately if already parsed)
function onDOMReady(fn) {
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', fn);
  } else {
    fn();
  }
}

// Execute when DOM is ready
onDOMReady(initializeChatApp);