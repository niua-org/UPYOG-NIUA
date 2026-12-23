import React, { useState, useMemo, useEffect, useCallback } from "react";
import { useTranslation } from "react-i18next";
import {
    SectionHeader,
    Card,
    CardTitle,
    FieldsRow,
    ColorField,
    PaletteSelectField,
    NumberField,
    TextField,
    SelectField,
    ShadowField,
    SubmitButton
} from "../../components/ThemeCustomizeComponents";
import PaletteFieldGroup from "../../components/PaletteFieldGroup";
import {
    PRIMARY_COLOR_FIELDS,
    TEXT_LINK_COLOR_FIELDS,
    BORDER_FEEDBACK_COLOR_FIELDS,
    BORDER_COLOR_TOKENS,
    BOX_SHADOW_COLOR_TOKENS,
    BUTTON_PRIMARY_FIELDS,
    BUTTON_SECONDARY_FIELDS,
    BUTTON_TERTIARY_FIELDS,
    BUTTON_INVERSE_FIELDS
} from "../../configs/colorFieldsConfig";
import { ThemeConfig } from "../../configs/ThemeConfig";
import { USER_TYPE_OPTIONS } from "../../configs/FormBuilderConfig";
import {
    Modal,
    Toast,
    RadioButtons,
    ThemePreviewIcon,
    ThemeBrandIcon,
    ThemeCommonIcon,
    ThemeGradientsIcon,
    ThemeTypographyIcon,
    ThemeBorderIcon,
    ThemeRadiusIcon,
    ThemeShadowsIcon,
    ThemeTextIcon
} from "@upyog/workbench-ui-react-components";

// ─── Default 15-Color Palette Definitions (Color01 to Color15) ─────────────────────────────────────
const DEFAULT_PALETTE = {
    Color01: "#a82227",
    Color02: "#6A4A91",
    Color03: "#C8602B",
    Color04: "#22394D",
    Color05: "#0B0C0C",
    Color06: "#505A5F",
    Color07: "#1D70B8",
    Color08: "#003078",
    Color09: "#D6D5D4",
    Color10: "#464646",
    Color11: "#a82227",
    Color12: "#D4351C",
    Color13: "#00703C",
    Color14: "#9E9E9E",
    Color15: "#FAFAFA",
};

const PALETTE_DESCRIPTIONS = {
    Color01: "Color01",
    Color02: "Color02",
    Color03: "Color03",
    Color04: "Color04",
    Color05: "Color05",
    Color06: "Color06",
    Color07: "Color07",
    Color08: "Color08",
    Color09: "Color09",
    Color10: "Color10",
    Color11: "Color11",
    Color12: "Color12",
    Color13: "Color13",
    Color14: "Color14",
    Color15: "Color15",
};

// Target MDMS environments selectable in the Save Theme modal
const ENVIRONMENT_OPTIONS = [
    { code: "UAT", name: "UAT" },
    { code: "DEVT", name: "DEVT" },
    { code: "PRO", name: "PRO" },
];

/**
 * LiveThemePreviewPanel Component
 * Renders a real-time simulated Employee Portal interface displaying live buttons,
 * typography, badges, cards, inputs, and gradients reflecting current theme Extend state.
 */
const LiveThemePreviewPanel = React.memo(({ themeExtend, palette }) => {
    const { t } = useTranslation();

    const primaryMain = themeExtend?.colors?.primary?.main || palette.Color01 || "#a82227";
    const primaryLight = themeExtend?.colors?.primary?.light || palette.Color02 || "#F18F5E";
    const secondaryColor = themeExtend?.colors?.secondary || palette.Color04 || "#22394D";
    const textPrimary = themeExtend?.colors?.text?.primary || palette.Color05 || "#0B0C0C";
    const textSecondary = themeExtend?.colors?.text?.secondary || palette.Color06 || "#505A5F";
    const linkNormal = themeExtend?.colors?.link?.normal || palette.Color07 || "#1D70B8";
    const borderColor = themeExtend?.borderColor?.primary || themeExtend?.colors?.border || palette.Color09 || "#D6D5D4";
    const inputBorderColor = themeExtend?.colors?.inputBorder || themeExtend?.colors?.["input-border"] || palette.Color10 || "#464646";
    const focusColor = themeExtend?.colors?.focus || palette.Color11 || "#a82227";
    const errorColor = themeExtend?.colors?.error || palette.Color12 || "#D4351C";
    const successColor = themeExtend?.colors?.success || palette.Color13 || "#00703C";

    const primaryGradient = themeExtend?.gradient?.primary || `linear-gradient(to right, ${primaryMain}, ${primaryLight})`;
    const secondaryGradient = themeExtend?.gradient?.secondary || `linear-gradient(to right, ${secondaryColor}, ${textSecondary})`;

    const fontFamilySans = themeExtend?.fontFamily?.sans?.[0] || "Roboto, sans-serif";
    const fontWeightRegular = themeExtend?.fontWeight?.regular || "400";
    const fontWeightMedium = themeExtend?.fontWeight?.medium || "500";
    const fontWeightBold = themeExtend?.fontWeight?.bold || "700";

    const borderRadiusMd = themeExtend?.borderRadius?.md || "8px";
    const borderWidthSm = themeExtend?.borderWidth?.sm || "1px";
    const boxShadowMd = themeExtend?.boxShadow?.md || "0 4px 6px -1px rgba(0, 0, 0, 0.1)";
    const boxShadowLg = themeExtend?.boxShadow?.lg || "0 10px 15px -3px rgba(0, 0, 0, 0.1)";

    const btnPrimaryBg = themeExtend?.button?.primary?.background || primaryMain;
    const btnPrimaryColor = themeExtend?.button?.primary?.color || "#FFFFFF";
    const btnSecondaryBg = themeExtend?.button?.secondary?.background || secondaryColor;
    const btnSecondaryColor = themeExtend?.button?.secondary?.color || "#FFFFFF";
    const btnTertiaryBg = themeExtend?.button?.tertiary?.background || textSecondary;
    const btnTertiaryColor = themeExtend?.button?.tertiary?.color || "#FFFFFF";
    const btnInverseBg = themeExtend?.button?.inverse?.background || "#FFFFFF";
    const btnInverseColor = themeExtend?.button?.inverse?.color || "#000000";

    return (
        <div className="live-theme-preview-wrapper" style={{ fontFamily: fontFamilySans }}>
            {/* Simulated Header */}
            <div className="preview-nav-header" style={{ background: secondaryColor }}>
                <div className="brand-section">
                    <div className="brand-icon-box" style={{ background: primaryMain }}>
                        U
                    </div>
                    <span className="brand-name" style={{ fontWeight: fontWeightBold }}>{t("WBH_PREVIEW_BRAND_NAME")}</span>
                </div>
                <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                    <span className="portal-tag" style={{ background: "rgba(255,255,255,0.15)", padding: "3px 10px", borderRadius: "12px" }}>
                        {t("WBH_PREVIEW_LIVE_UI")}
                    </span>
                    <span style={{ width: "8px", height: "8px", borderRadius: "50%", background: successColor }} />
                </div>
            </div>

            {/* Simulated Hero Banner */}
            <div className="preview-hero-banner" style={{ background: primaryGradient }}>
                <h3 className="hero-title" style={{ fontWeight: fontWeightBold }}>
                    {t("WBH_PREVIEW_HERO_TITLE")}
                </h3>
                <p className="hero-subtitle" style={{ fontWeight: fontWeightRegular }}>
                    {t("WBH_PREVIEW_HERO_SUBTITLE")}
                </p>
            </div>

            <div className="preview-content-body">
                {/* Buttons Preview Card */}
                <div className="preview-card-block" style={{ borderRadius: borderRadiusMd, border: `${borderWidthSm} solid ${borderColor}`, boxShadow: boxShadowMd }}>
                    <h4 className="card-block-title" style={{ fontWeight: fontWeightBold, color: textPrimary }}>
                        {t("WBH_PREVIEW_BUTTON_ACTIONS")}
                    </h4>
                    <div className="buttons-flex-row">
                        <button className="preview-action-btn" style={{ background: btnPrimaryBg, color: btnPrimaryColor, borderRadius: borderRadiusMd, fontWeight: fontWeightMedium }}>
                            {t("WBH_PREVIEW_BTN_PRIMARY")}
                        </button>
                        <button className="preview-action-btn" style={{ background: btnSecondaryBg, color: btnSecondaryColor, borderRadius: borderRadiusMd, fontWeight: fontWeightMedium }}>
                            {t("WBH_PREVIEW_BTN_SECONDARY")}
                        </button>
                        <button className="preview-action-btn" style={{ background: btnTertiaryBg, color: btnTertiaryColor, borderRadius: borderRadiusMd, fontWeight: fontWeightMedium }}>
                            {t("WBH_PREVIEW_BTN_TERTIARY")}
                        </button>
                        <button className="preview-action-btn" style={{ background: btnInverseBg, color: btnInverseColor, border: `1px solid ${borderColor}`, borderRadius: borderRadiusMd, fontWeight: fontWeightMedium }}>
                            {t("WBH_PREVIEW_BTN_INVERSE")}
                        </button>
                    </div>
                </div>

                {/* Form Controls & Badges */}
                <div style={{ display: "flex", flexDirection: "column", gap: "12px" }}>
                    <div className="preview-card-block" style={{ borderRadius: borderRadiusMd, border: `${borderWidthSm} solid ${borderColor}`, boxShadow: boxShadowMd }}>
                        <h4 style={{ margin: "0 0 8px 0", fontSize: "12.5px", fontWeight: fontWeightBold, color: textPrimary }}>
                            {t("WBH_PREVIEW_INPUTS_TITLE")}
                        </h4>
                        <div style={{ display: "flex", flexDirection: "column", gap: "8px" }}>
                            <input
                                type="text"
                                value={t("WBH_PREVIEW_STANDARD_FIELD")}
                                readOnly
                                style={{ padding: "7px 10px", borderRadius: "6px", border: `1px solid ${inputBorderColor}`, fontSize: "12px", color: textPrimary, width: "100%", boxSizing: "border-box" }}
                            />
                            <input
                                type="text"
                                value={t("WBH_PREVIEW_FOCUSED_FIELD")}
                                readOnly
                                style={{ padding: "7px 10px", borderRadius: "6px", border: `1.5px solid ${focusColor}`, boxShadow: `0 0 0 3px ${focusColor}22`, fontSize: "12px", color: textPrimary, width: "100%", boxSizing: "border-box" }}
                            />
                        </div>
                    </div>

                    <div className="preview-card-block" style={{ borderRadius: borderRadiusMd, border: `${borderWidthSm} solid ${borderColor}`, boxShadow: boxShadowMd }}>
                        <h4 style={{ margin: "0 0 8px 0", fontSize: "12.5px", fontWeight: fontWeightBold, color: textPrimary }}>
                            {t("WBH_PREVIEW_STATUS_BADGES")}
                        </h4>
                        <div style={{ display: "flex", gap: "6px", flexWrap: "wrap", alignItems: "center" }}>
                            <span style={{ background: `${successColor}15`, color: successColor, border: `1px solid ${successColor}40`, padding: "3px 8px", borderRadius: "10px", fontSize: "11px", fontWeight: fontWeightBold }}>
                                {t("WBH_PREVIEW_STATUS_SUCCESS")}
                            </span>
                            <span style={{ background: `${errorColor}15`, color: errorColor, border: `1px solid ${errorColor}40`, padding: "3px 8px", borderRadius: "10px", fontSize: "11px", fontWeight: fontWeightBold }}>
                                {t("WBH_PREVIEW_STATUS_ERROR")}
                            </span>
                            <span style={{ background: `${focusColor}15`, color: focusColor, border: `1px solid ${focusColor}40`, padding: "3px 8px", borderRadius: "10px", fontSize: "11px", fontWeight: fontWeightBold }}>
                                {t("WBH_PREVIEW_STATUS_ACTIVE")}
                            </span>
                        </div>
                    </div>
                </div>

                {/* Typography & Link */}
                <div className="preview-card-block" style={{ borderRadius: borderRadiusMd, border: `${borderWidthSm} solid ${borderColor}`, boxShadow: boxShadowLg }}>
                    <h4 style={{ margin: "0 0 4px 0", fontSize: "14px", fontWeight: fontWeightBold, color: textPrimary }}>
                        {t("WBH_PREVIEW_TYPOGRAPHY_TITLE")}
                    </h4>
                    <p style={{ margin: "0 0 8px 0", fontSize: "12px", color: textSecondary, fontWeight: fontWeightRegular }}>
                        {t("WBH_PREVIEW_BODY_SAMPLE")} <a href="#preview" onClick={(e) => e.preventDefault()} style={{ color: linkNormal, fontWeight: fontWeightMedium, textDecoration: "underline" }}>{t("WBH_PREVIEW_INTERACTIVE_LINK")}</a>.
                    </p>
                    <div style={{ background: secondaryGradient, height: "6px", borderRadius: "3px" }} />
                </div>
            </div>
        </div>
    );
});

LiveThemePreviewPanel.displayName = "LiveThemePreviewPanel";

/**
 * Helper to update nested object properties immutably without JSON.parse/stringify overhead.
 */
const setNestedValue = (obj, keys, value) => {
    if (!keys || keys.length === 0) return value;
    const [head, ...tail] = keys;
    return {
        ...obj,
        [head]: tail.length === 0 ? value : setNestedValue(obj?.[head] || {}, tail, value),
    };
};

/**
 * EmployeeThemeBuilder Component
 * Provides a clean, modern UI allowing administrators and designers to configure
 * the full ThemeConfig.
 * 
 * First Step: Define base Color01 to Color15 color palette slots using color pickers.
 * Subsequent Steps: Select colors exclusively via predefined palette dropdowns.
 */
const EmployeeThemeBuilder = () => {
    
    const { t } = useTranslation();

    // Load default base structure from ThemeConfig
    const initialConfig = useMemo(() => {
        return ThemeConfig?.[0]?.config?.theme?.extend || {};
    }, []);

    // Palette State (Color01 to Color15)
    const [palette, setPalette] = useState(DEFAULT_PALETTE);

    // Full Theme Extended State
    const [themeExtend, setThemeExtend] = useState(initialConfig);

    // Active UI States
    const [activeTab, setActiveTab] = useState("palette");
    const [showJsonModal, setShowJsonModal] = useState(false);
    const [showSaveModal, setShowSaveModal] = useState(false);
    const [openPreviewAfterSave, setOpenPreviewAfterSave] = useState(false);
    const [themeName, setThemeName] = useState("Employee Theme");
    const [isDefaultTheme, setIsDefaultTheme] = useState(true);
    // Who the theme is for (CITIZEN / EMPLOYEE), chosen in the save popup. upyog-ui loads the theme matching its route.
    const [themeType, setThemeType] = useState(USER_TYPE_OPTIONS[0].code);
    const [environment, setEnvironment] = useState(() => {
        const configuredEnv = window?.globalConfigs?.getConfig?.("THEME_ENVIRONMENT");
        return ENVIRONMENT_OPTIONS.some((opt) => opt.code === configuredEnv) ? configuredEnv : ENVIRONMENT_OPTIONS[0].code;
    });
    const [copiedJson, setCopiedJson] = useState(false);
    const [toast, setToast] = useState(null);

    // Auto-dismiss toast notification after 5 seconds
    useEffect(() => {
        if (toast) {
            const timer = setTimeout(() => {
                setToast(null);
            }, 5000);
            return () => clearTimeout(timer);
        }
    }, [toast]);

    /**
     * Updates a single color in the Color01-Color15 palette and dynamically propagates it
     * to matching theme tokens if configured.
     */
    const handlePaletteChange = useCallback((key, newValue) => {
        setPalette((prevPalette) => ({ ...prevPalette, [key]: newValue }));

        // Dynamic Binding: Update corresponding themeExtend color keys automatically
        setThemeExtend((prev) => {
            const nextColors = { ...prev.colors };
            if (key === "Color01") nextColors.primary = { ...(nextColors.primary || {}), main: newValue };
            if (key === "Color02") nextColors.tertiary = { ...(nextColors.tertiary || {}), main: newValue };
            if (key === "Color03") nextColors.primary = { ...(nextColors.primary || {}), dark: newValue };
            if (key === "Color04") nextColors.secondary = newValue;
            if (key === "Color05") nextColors.text = { ...(nextColors.text || {}), primary: newValue };
            if (key === "Color06") nextColors.text = { ...(nextColors.text || {}), secondary: newValue };
            if (key === "Color07") nextColors.link = { ...(nextColors.link || {}), normal: newValue };
            if (key === "Color08") nextColors.link = { ...(nextColors.link || {}), hover: newValue };
            if (key === "Color09") nextColors.border = newValue;
            if (key === "Color10") {
                nextColors["input-border"] = newValue;
                nextColors.inputBorder = newValue;
            }
            if (key === "Color11") nextColors.focus = newValue;
            if (key === "Color12") nextColors.error = newValue;
            if (key === "Color13") nextColors.success = newValue;

            const nextBorderColor = { ...(prev.borderColor || {}) };
            if (key === "Color01") nextBorderColor.primary = newValue;
            if (key === "Color04") nextBorderColor.secondary = newValue;
            if (key === "Color06") nextBorderColor.tertiary = newValue;
            if (key === "Color14") nextBorderColor.quaternary = newValue;
            if (key === "Color09") nextBorderColor.quinary = newValue;
            if (key === "Color15") nextBorderColor.senary = newValue;

            const nextBoxShadowColor = { ...(prev.boxShadowColor || {}) };
            if (key === "Color01") nextBoxShadowColor.primary = newValue;
            if (key === "Color04") nextBoxShadowColor.secondary = newValue;
            if (key === "Color06") nextBoxShadowColor.tertiary = newValue;
            if (key === "Color14") nextBoxShadowColor.quaternary = newValue;
            if (key === "Color09") nextBoxShadowColor.quinary = newValue;
            if (key === "Color15") nextBoxShadowColor.senary = newValue;

            const nextButton = { ...(prev.button || {}) };
            if (key === "Color01") nextButton.primary = { ...(nextButton.primary || {}), background: newValue };
            if (key === "Color04") nextButton.secondary = { ...(nextButton.secondary || {}), background: newValue };
            if (key === "Color06") nextButton.tertiary = { ...(nextButton.tertiary || {}), background: newValue };
            if (key === "Color15") nextButton.inverse = { ...(nextButton.inverse || {}), background: newValue };

            return {
                ...prev,
                colors: nextColors,
                borderColor: nextBorderColor,
                boxShadowColor: nextBoxShadowColor,
                button: nextButton,
            };
        });
    }, []);

    /**
     * Nested field value update helper using dot notation paths (lightning fast, shallow copy).
     */
    const handleThemeFieldChange = useCallback((path, value) => {
        setThemeExtend((prev) => setNestedValue(prev, path.split("."), value));
    }, []);

    /**
     * Parses linear-gradient string to extract direction, color1, and color2 or returns fallbacks.
     */
    const parseGradientDetails = useCallback((gradientStr, fallbackKey1 = "Color01", fallbackKey2 = "Color02") => {
        const defaultColor1 = palette[fallbackKey1] || DEFAULT_PALETTE[fallbackKey1];
        const defaultColor2 = palette[fallbackKey2] || DEFAULT_PALETTE[fallbackKey2];

        if (!gradientStr) {
            return { direction: "to right", color1: defaultColor1, color2: defaultColor2 };
        }

        let direction = "to right";
        if (gradientStr.includes("to left")) direction = "to left";
        else if (gradientStr.includes("to top")) direction = "to top";
        else if (gradientStr.includes("to bottom")) direction = "to bottom";
        else if (gradientStr.includes("to right")) direction = "to right";

        const hexes = gradientStr.match(/#(?:[0-9a-fA-F]{3}){1,2}\b/g);
        const color1 = hexes && hexes[0] ? hexes[0] : defaultColor1;
        const color2 = hexes && hexes[1] ? hexes[1] : defaultColor2;

        return { direction, color1, color2 };
    }, [palette]);

    const handleGradientChange = useCallback((gKey, direction, color1, color2) => {
        const newGradientValue = `linear-gradient(${direction}, ${color1}, ${color2})`;
        handleThemeFieldChange(`gradient.${gKey}`, newGradientValue);
    }, [handleThemeFieldChange]);

    // Compile final JSON structure matching ThemeConfig object format
    const compiledFullConfig = useMemo(() => {
        return {
            tenantId: Digit.ULBService.getStateId(),
            themeType,
            configType: "THEME",
            themeName: themeName || "Employee Theme",
            environment,
            isActive: true,
            setAsDefault: isDefaultTheme,
            config: {
                theme: {
                    screens: { dt: "780px" },
                    extend: themeExtend,
                },
            },
        };
    }, [themeExtend, themeName, environment, isDefaultTheme, themeType]);

    const handleCopyJson = useCallback(() => {
        navigator.clipboard?.writeText(JSON.stringify(compiledFullConfig, null, 2)).then(() => {
            setCopiedJson(true);
            setTimeout(() => setCopiedJson(false), 2000);
        });
    }, [compiledFullConfig]);

    // upyog-ui URL for preview: uses UPYOG_UI_ORIGIN if configured, localhost:3001 in local dev, or current origin on live.
    const isLocalhost =
        typeof window !== "undefined" &&
        (window.location.hostname === "localhost" || window.location.hostname === "127.0.0.1");
    const upyogUiOrigin = (
        window?.globalConfigs?.getConfig?.("UPYOG_UI_ORIGIN") ||
        (isLocalhost ? "http://localhost:3001" : typeof window !== "undefined" ? window.location.origin : "")
    ).replace(/\/$/, "");
    const previewUrl = `${upyogUiOrigin}/upyog-ui/${themeType.toLowerCase()}/login`;

    // Shared modal opener for both Save and Save & Preview (avoids duplicating modal/save logic)
    const openSaveThemeModal = useCallback((shouldPreview = false) => {
        setOpenPreviewAfterSave(shouldPreview);
        setShowSaveModal(true);
    }, []);

    const handleSaveTheme = useCallback(() => openSaveThemeModal(false), [openSaveThemeModal]);
    const handlePreviewTheme = useCallback(() => openSaveThemeModal(true), [openSaveThemeModal]);

    // Confirms and triggers API call after clicking Save in modal popup
    const handleConfirmSaveTheme = useCallback(async () => {
        if (!themeName || !themeName.trim()) {
            setToast({
                key: "error",
                label: t("WBH_THEME_NAME_REQUIRED"),
            });
            return;
        }

        if (!compiledFullConfig.tenantId) {
            setToast({
                key: "error",
                label: t("WBH_THEME_TENANT_MISSING"),
            });
            return;
        }

        const payload = { config: compiledFullConfig };

        try {
            const response = await Digit.CustomService.getResponse({
                url: "/mdms-v2/v1/config/_create",
                method: "POST",
                userService: true,
                body: payload,
            });

            setShowSaveModal(false);
            setToast({
                key: "success",
                label: t("WBH_EMPLOYEE_THEME_SAVE_SUCCESS"),
            });

            if (openPreviewAfterSave) {
                setOpenPreviewAfterSave(false);
                // Pass the newly created theme's ID in the query string so upyog-ui previews that specific theme
                const themeId = response?.Configs?.[0]?.id || response?.config?.id || response?.id;
                const targetUrl = themeId
                    ? `${previewUrl}?themeId=${encodeURIComponent(themeId)}`
                    : previewUrl;
                window.open(targetUrl, "_blank", "noopener,noreferrer");
            }
        } catch (err) {
            console.error("Save Theme API Error:", err);
            const errorMessage =
                err?.response?.data?.Errors?.[0]?.message ||
                err?.response?.data?.Errors?.[0]?.code ||
                err?.message ||
                t("WBH_EMPLOYEE_THEME_SAVE_ERROR");

            setToast({
                key: "error",
                label: errorMessage,
            });
        }
    }, [themeName, isDefaultTheme, compiledFullConfig, t, openPreviewAfterSave, previewUrl]);
    return (
        <div className="employee-theme-builder-wrapper">
            {/* Modern Header Banner */}
            <div className="theme-builder-header-banner">
                <div className="header-text-container">
                    <h2 className="header-title">
                        {t("WBH_EMPLOYEE_THEME_BUILDER")}
                    </h2>
                    <p className="header-description">
                        {t("WBH_THEME_BUILDER_DESC")}
                    </p>
                </div>

                <div className="header-actions-container">
                    <button
                        onClick={handlePreviewTheme}
                        className="preview-json-btn"
                        type="button"
                    >
                        <ThemePreviewIcon fill="#FFFFFF" width="16" height="16" />
                        {t("WBH_PREVIEW")}
                    </button>
                    <button
                        onClick={() => setShowJsonModal(true)}
                        className="preview-json-btn"
                        type="button"
                    >
                        <ThemePreviewIcon fill="#FFFFFF" width="16" height="16" />
                        {t("WBH_PREVIEW_JSON")}
                    </button>
                    <SubmitButton
                        label={t("WBH_SAVE_THEME")}
                        onClick={handleSaveTheme}
                    />
                </div>
            </div>

            {/* Sleek Modern Pill Tabs with upyog-ui support status badges */}
            <div className="theme-builder-tabs-container">
                {[
                    { id: "palette", label: t("WBH_TAB_PALETTE"), badge: t("WBH_BADGE_LIVE"), badgeBg: "#DCFCE7", badgeColor: "#166534", hint: t("WBH_TAB_PALETTE_HINT") },
                    { id: "colors", label: t("WBH_TAB_COLORS"), badge: t("WBH_BADGE_LIVE"), badgeBg: "#DCFCE7", badgeColor: "#166534", hint: t("WBH_TAB_COLORS_HINT") },
                    { id: "gradients", label: t("WBH_TAB_GRADIENTS"), badge: t("WBH_BADGE_NOT_WIRED"), badgeBg: "#F1F5F9", badgeColor: "#64748B", hint: t("WBH_TAB_GRADIENTS_HINT") },
                    { id: "typography", label: t("WBH_TAB_TYPOGRAPHY"), badge: t("WBH_BADGE_PARTIAL"), badgeBg: "#FEF3C7", badgeColor: "#92400E", hint: t("WBH_TAB_TYPOGRAPHY_HINT") },
                    { id: "layout", label: t("WBH_TAB_LAYOUT"), badge: t("WBH_BADGE_PARTIAL"), badgeBg: "#FEF3C7", badgeColor: "#92400E", hint: t("WBH_TAB_LAYOUT_HINT") },
                    { id: "shadows", label: t("WBH_TAB_SHADOWS"), badge: t("WBH_BADGE_NOT_WIRED"), badgeBg: "#F1F5F9", badgeColor: "#64748B", hint: t("WBH_TAB_SHADOWS_HINT") },
                    { id: "buttons", label: t("WBH_TAB_BUTTONS"), badge: t("WBH_BADGE_PARTIAL"), badgeBg: "#FEF3C7", badgeColor: "#92400E", hint: t("WBH_TAB_BUTTONS_HINT") },
                ].map((tab) => {
                    const isActive = activeTab === tab.id;
                    return (
                        <button
                            key={tab.id}
                            onClick={() => setActiveTab(tab.id)}
                            className={`theme-tab-btn ${isActive ? "active" : ""}`}
                            title={tab.hint}
                            style={{ display: "inline-flex", alignItems: "center", gap: "6px" }}
                        >
                            <span>{tab.label}</span>
                            <span
                                style={{
                                    fontSize: "10px",
                                    fontWeight: 700,
                                    padding: "1px 6px",
                                    borderRadius: "999px",
                                    backgroundColor: tab.badgeBg,
                                    color: tab.badgeColor,
                                    lineHeight: "14px",
                                }}
                            >
                                {tab.badge}
                            </span>
                        </button>
                    );
                })}
            </div>

            {/* ── STEP 1: Color01 to Color15 Palette Configuration ───────────────────────────────── */}
            {activeTab === "palette" && (
                <div>
                    <SectionHeader number={1} title={t("WBH_PALETTE_SECTION_TITLE")} />
                    <Card className="theme-card-margin">
                        <CardTitle
                            icon={<ThemeBrandIcon fill="#000000" width="20" height="20" />}
                            title={t("WBH_PALETTE_CARD_TITLE")}
                            description={t("WBH_PALETTE_CARD_DESC")}
                        />
                        <div className="palette-grid-container">
                            {Object.keys(DEFAULT_PALETTE).map((cKey) => {
                                const colorVal = palette[cKey];
                                return (
                                    <div
                                        key={cKey}
                                        style={{
                                            border: "1.5px solid #E2E8F0",
                                            borderRadius: "10px",
                                            padding: "14px",
                                            backgroundColor: "#FFFFFF",
                                            boxShadow: "0 2px 6px rgba(0,0,0,0.02)",
                                            transition: "transform 0.2s ease, box-shadow 0.2s ease",
                                        }}
                                    >
                                        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: "10px" }}>
                                            <span
                                                style={{
                                                    fontWeight: "800",
                                                    fontSize: "12px",
                                                    color: "#a82227",
                                                    backgroundColor: "#FFF5F5",
                                                    padding: "2px 8px",
                                                    borderRadius: "12px",
                                                    border: "1px solid #FFE3E3",
                                                }}
                                            >
                                                {cKey}
                                            </span>
                                        </div>
                                        <ColorField
                                            label=""
                                            value={colorVal}
                                            onChange={(v) => handlePaletteChange(cKey, v)}
                                        />
                                    </div>
                                );
                            })}
                        </div>
                    </Card>
                </div>
            )}

            {/* ── STEP 2: Theme Colors Mapping (Predefined Palette Dropdowns) ──────────── */}
            {activeTab === "colors" && (
                <div>
                    <SectionHeader number={2} title={t("WBH_THEME_COLOR_ASSIGNMENT")} />
                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeBrandIcon fill="#000000" width="20" height="20" />} title={t("WBH_PRIMARY_COLORS")} description={t("WBH_PRIMARY_COLORS_DESC")} />
                        <PaletteFieldGroup
                            fields={PRIMARY_COLOR_FIELDS}
                            themeExtend={themeExtend}
                            palette={palette}
                            paletteDescriptions={PALETTE_DESCRIPTIONS}
                            onChange={handleThemeFieldChange}
                            t={t}
                        />
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeTextIcon fill="#000000" width="20" height="20" />} title={t("WBH_TEXT_AND_LINKS")} description={t("WBH_TEXT_AND_LINKS_DESC")} />
                        <PaletteFieldGroup
                            fields={TEXT_LINK_COLOR_FIELDS}
                            themeExtend={themeExtend}
                            palette={palette}
                            paletteDescriptions={PALETTE_DESCRIPTIONS}
                            onChange={handleThemeFieldChange}
                            t={t}
                        />
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeBorderIcon fill="#000000" width="20" height="20" />} title={t("WBH_BORDERS_AND_FEEDBACK")} description={t("WBH_BORDERS_AND_FEEDBACK_DESC")} />
                        <PaletteFieldGroup
                            fields={BORDER_FEEDBACK_COLOR_FIELDS}
                            themeExtend={themeExtend}
                            palette={palette}
                            paletteDescriptions={PALETTE_DESCRIPTIONS}
                            onChange={handleThemeFieldChange}
                            t={t}
                        />
                    </Card>
                </div>
            )}

            {/* ── STEP 3: Gradients Configuration ────────────────────────────────────── */}
            {activeTab === "gradients" && (
                <div>
                    <SectionHeader number={3} title={t("WBH_GRADIENTS_CONFIG")} />
                    {[
                        { key: "primary", title: t("WBH_GRADIENT_PRIMARY"), fallback1: "Color01", fallback2: "Color02" },
                        { key: "secondary", title: t("WBH_GRADIENT_SECONDARY"), fallback1: "Color04", fallback2: "Color06" },
                        { key: "tertiary", title: t("WBH_GRADIENT_TERTIARY"), fallback1: "Color03", fallback2: "Color02" },
                        { key: "quaternary", title: t("WBH_GRADIENT_QUATERNARY"), fallback1: "Color06", fallback2: "Color14" },
                        { key: "quinary", title: t("WBH_GRADIENT_QUINARY"), fallback1: "Color14", fallback2: "Color15" },
                        { key: "senary", title: t("WBH_GRADIENT_SENARY"), fallback1: "Color15", fallback2: "Color09" },
                    ].map((gItem) => {
                        const currentGradientStr = themeExtend?.gradient?.[gItem.key] || `linear-gradient(to right, ${palette[gItem.fallback1] || DEFAULT_PALETTE[gItem.fallback1]}, ${palette[gItem.fallback2] || DEFAULT_PALETTE[gItem.fallback2]})`;
                        const { direction, color1, color2 } = parseGradientDetails(currentGradientStr, gItem.fallback1, gItem.fallback2);

                        return (
                            <Card key={gItem.key} className="theme-card-margin">
                                <CardTitle
                                    icon={<ThemeGradientsIcon fill="#000000" width="20" height="20" />}
                                    title={gItem.title}
                                    description={t("WBH_GRADIENT_CARD_DESC")}
                                />
                                {/* Gradient Live Swatch Banner */}
                                <div
                                    style={{
                                        height: "44px",
                                        borderRadius: "10px",
                                        background: currentGradientStr,
                                        boxShadow: "0 2px 10px rgba(0,0,0,0.06)",
                                        border: "1px solid #E2E8F0",
                                        marginBottom: "16px",
                                        display: "flex",
                                        alignItems: "center",
                                        justifyContent: "flex-start",
                                        padding: "0 24px",
                                        color: "#FFFFFF",
                                        fontWeight: "700",
                                        fontSize: "13px",
                                        textShadow: "0 1px 3px rgba(0,0,0,0.7)",
                                        letterSpacing: "0.5px"
                                    }}
                                >
                                    {currentGradientStr}
                                </div>
                                <FieldsRow>
                                    <SelectField
                                        label={t("WBH_GRADIENT_DIRECTION")}
                                        value={direction}
                                        options={[
                                            { label: t("WBH_GRADIENT_DIR_RIGHT"), value: "to right" },
                                            { label: t("WBH_GRADIENT_DIR_LEFT"), value: "to left" },
                                            { label: t("WBH_GRADIENT_DIR_TOP"), value: "to top" },
                                            { label: t("WBH_GRADIENT_DIR_BOTTOM"), value: "to bottom" }
                                        ]}
                                        onChange={(newDir) => handleGradientChange(gItem.key, newDir, color1, color2)}
                                    />
                                    <PaletteSelectField
                                        label={t("WBH_GRADIENT_START_COLOR")}
                                        value={color1}
                                        palette={palette}
                                        paletteDescriptions={PALETTE_DESCRIPTIONS}
                                        onChange={(newC1) => handleGradientChange(gItem.key, direction, newC1, color2)}
                                    />
                                    <PaletteSelectField
                                        label={t("WBH_GRADIENT_END_COLOR")}
                                        value={color2}
                                        palette={palette}
                                        paletteDescriptions={PALETTE_DESCRIPTIONS}
                                        onChange={(newC2) => handleGradientChange(gItem.key, direction, color1, newC2)}
                                    />
                                </FieldsRow>
                            </Card>
                        );
                    })}
                </div>
            )}

            {/* ── STEP 4: Typography ─────────────────────────────────────────────────── */}
            {activeTab === "typography" && (
                <div>
                    <SectionHeader number={4} title={t("WBH_TYPOGRAPHY_SETTINGS")} />
                    <div style={{ margin: "0 0 12px 0", padding: "8px 12px", borderRadius: "6px", background: "#FEF3C7", color: "#92400E", fontSize: "12.5px" }}>
                        {t("WBH_TYPOGRAPHY_STATUS_NOTE")}
                    </div>
                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeTypographyIcon fill="#000000" width="20" height="20" />} title={t("WBH_FONT_FAMILY")} description={t("WBH_FONT_FAMILY_DESC")} />
                        <FieldsRow>
                            <SelectField
                                label={t("WBH_SANS_FONT_FAMILY")}
                                value={themeExtend?.fontFamily?.sans?.[0] || "Roboto"}
                                options={["Roboto", "Inter", "Open Sans", "Poppins", "Nunito", "Montserrat"]}
                                onChange={(v) => handleThemeFieldChange("fontFamily.sans", [v, "sans-serif"])}
                            />
                            <SelectField
                                label={t("WBH_CONDENSED_FONT_FAMILY")}
                                value={themeExtend?.fontFamily?.rc?.[0] || "Roboto Condensed"}
                                options={["Roboto Condensed", "Arial Narrow", "Oswald"]}
                                onChange={(v) => handleThemeFieldChange("fontFamily.rc", [v, "sans-serif"])}
                            />
                        </FieldsRow>
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeTypographyIcon fill="#000000" width="20" height="20" />} title={t("WBH_FONT_WEIGHTS")} description={t("WBH_FONT_WEIGHTS_DESC")} />
                        <FieldsRow>
                            <NumberField
                                label={t("WBH_REGULAR_WEIGHT")}
                                value={themeExtend?.fontWeight?.regular || "400"}
                                onChange={(v) => handleThemeFieldChange("fontWeight.regular", String(v))}
                            />
                            <NumberField
                                label={t("WBH_MEDIUM_WEIGHT")}
                                value={themeExtend?.fontWeight?.medium || "500"}
                                onChange={(v) => handleThemeFieldChange("fontWeight.medium", String(v))}
                            />
                            <NumberField
                                label={t("WBH_BOLD_WEIGHT")}
                                value={themeExtend?.fontWeight?.bold || "700"}
                                onChange={(v) => handleThemeFieldChange("fontWeight.bold", String(v))}
                            />
                        </FieldsRow>
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeTypographyIcon fill="#000000" width="20" height="20" />} title={t("WBH_FONT_SIZES")} description={t("WBH_FONT_SIZES_DESC")} />
                        <FieldsRow>
                            {Object.entries(themeExtend?.fontSize || {}).map(([sKey, sVal]) => (
                                <NumberField
                                    key={sKey}
                                    label={`${t("WBH_SIZE")} ${sKey.toUpperCase()}`}
                                    value={sVal}
                                    unit="px"
                                    onChange={(v) => handleThemeFieldChange(`fontSize.${sKey}`, v)}
                                />
                            ))}
                        </FieldsRow>
                    </Card>
                </div>
            )}

            {/* ── STEP 5: Spacing, Border & Radius ─────────────────────────────────── */}
            {activeTab === "layout" && (
                <div>
                    <SectionHeader number={5} title={t("WBH_LAYOUT_SETTINGS")} />
                    <div style={{ margin: "0 0 12px 0", padding: "8px 12px", borderRadius: "6px", background: "#FEF3C7", color: "#92400E", fontSize: "12.5px" }}>
                        {t("WBH_LAYOUT_STATUS_NOTE")}
                    </div>
                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeBorderIcon fill="#000000" width="20" height="20" />} title={t("WBH_SPACING_TOKENS")} description={t("WBH_SPACING_TOKENS_DESC")} />
                        <FieldsRow>
                            {Object.entries(themeExtend?.spacing || {}).map(([spKey, spVal]) => {
                                if (spKey.includes("/")) return null;
                                return (
                                    <NumberField
                                        key={spKey}
                                        label={`${t("WBH_SPACING")} ${spKey.toUpperCase()}`}
                                        value={spVal}
                                        unit="px"
                                        onChange={(v) => handleThemeFieldChange(`spacing.${spKey}`, v)}
                                    />
                                );
                            })}
                        </FieldsRow>
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeRadiusIcon fill="#000000" width="20" height="20" />} title={t("WBH_BORDER_RADIUS_TOKENS")} description={t("WBH_BORDER_RADIUS_TOKENS_DESC")} />
                        <FieldsRow>
                            {Object.entries(themeExtend?.borderRadius || {}).map(([rKey, rVal]) => (
                                <NumberField
                                    key={rKey}
                                    label={`${t("WBH_RADIUS")} ${rKey.toUpperCase()}`}
                                    value={rVal}
                                    unit="px"
                                    onChange={(v) => handleThemeFieldChange(`borderRadius.${rKey}`, v)}
                                />
                            ))}
                        </FieldsRow>
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeBorderIcon fill="#000000" width="20" height="20" />} title={t("WBH_BORDER_WIDTH_TOKENS")} description={t("WBH_BORDER_WIDTH_TOKENS_DESC")} />
                        <FieldsRow>
                            {Object.entries(themeExtend?.borderWidth || {}).map(([wKey, wVal]) => (
                                <NumberField
                                    key={wKey}
                                    label={`${t("WBH_WIDTH")} ${wKey.toUpperCase()}`}
                                    value={wVal}
                                    unit="px"
                                    onChange={(v) => handleThemeFieldChange(`borderWidth.${wKey}`, v)}
                                />
                            ))}
                        </FieldsRow>
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeBorderIcon fill="#000000" width="20" height="20" />} title={t("WBH_BORDER_COLORS")} description={t("WBH_BORDER_COLORS_DESC")} />
                        <PaletteFieldGroup
                            fields={BORDER_COLOR_TOKENS}
                            themeExtend={themeExtend}
                            palette={palette}
                            paletteDescriptions={PALETTE_DESCRIPTIONS}
                            onChange={handleThemeFieldChange}
                            t={t}
                        />
                    </Card>
                </div>
            )}

            {/* ── STEP 6: Shadows ────────────────────────────────────────────────────── */}
            {activeTab === "shadows" && (
                <div>
                    <SectionHeader number={6} title={t("WBH_BOX_SHADOWS")} />
                    {Object.entries(themeExtend?.boxShadow || {}).map(([shKey, shVal]) => (
                        <Card key={shKey} className="theme-card-margin">
                            <CardTitle icon={<ThemeShadowsIcon fill="#000000" width="20" height="20" />} title={`${t("WBH_SHADOW")} ${shKey.toUpperCase()}`} description={t("WBH_SHADOW_CARD_DESC")} />
                            <ShadowField
                                label={`${t("WBH_SHADOW")} ${shKey.toUpperCase()}`}
                                value={shVal}
                                palette={palette}
                                paletteDescriptions={PALETTE_DESCRIPTIONS}
                                onChange={(v) => handleThemeFieldChange(`boxShadow.${shKey}`, v)}
                            />
                            {/* Live Interactive In-Card Shadow Preview Box */}
                            <div
                                style={{
                                    marginTop: "16px",
                                    padding: "18px 20px",
                                    backgroundColor: "#FFFFFF",
                                    borderRadius: themeExtend?.borderRadius?.md || "10px",
                                    boxShadow: shVal,
                                    border: "1px solid #F1F5F9",
                                    display: "flex",
                                    alignItems: "center",
                                    justify: "center",
                                    minHeight: "44px"
                                }}
                            >
                                <span style={{ fontWeight: "700", fontSize: "13.5px", color: themeExtend?.colors?.text?.primary || "#1E293B" }}>
                                    {t("WBH_LIVE_ELEVATION_PREVIEW")}
                                </span>
                            </div>
                        </Card>
                    ))}
                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeShadowsIcon fill="#000000" width="20" height="20" />} title={t("WBH_BOX_SHADOW_COLORS")} description={t("WBH_BOX_SHADOW_COLORS_DESC")} />
                        <PaletteFieldGroup
                            fields={BOX_SHADOW_COLOR_TOKENS}
                            themeExtend={themeExtend}
                            palette={palette}
                            paletteDescriptions={PALETTE_DESCRIPTIONS}
                            onChange={handleThemeFieldChange}
                            t={t}
                        />
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeShadowsIcon fill="#000000" width="20" height="20" />} title={t("WBH_BOX_SHADOW_OPACITY")} description={t("WBH_BOX_SHADOW_OPACITY_DESC")} />
                        <FieldsRow>
                            {Object.entries(themeExtend?.boxShadowOpacity || {
                                sm: "0.05",
                                md: "0.1",
                                lg: "0.15",
                                xl: "0.2",
                                "2xl": "0.25",
                            }).map(([opKey, opVal]) => (
                                <NumberField
                                    key={opKey}
                                    label={`${t("WBH_OPACITY")} ${opKey.toUpperCase()}`}
                                    value={opVal}
                                    step="0.01"
                                    onChange={(v) => handleThemeFieldChange(`boxShadowOpacity.${opKey}`, String(v))}
                                />
                            ))}
                        </FieldsRow>
                    </Card>
                </div>
            )}

            {/* ── STEP 7: Buttons (Predefined Palette Dropdowns) ────────────────────── */}
            {activeTab === "buttons" && (
                <div>
                    <SectionHeader number={7} title={t("WBH_BUTTON_STYLES")} />
                    <div style={{ margin: "0 0 12px 0", padding: "8px 12px", borderRadius: "6px", background: "#FEF3C7", color: "#92400E", fontSize: "12.5px" }}>
                        {t("WBH_BUTTONS_STATUS_NOTE")}
                    </div>
                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeTextIcon fill="#000000" width="20" height="20" />} title={t("WBH_PRIMARY_BUTTON")} description={t("WBH_PRIMARY_BUTTON_DESC")} />
                        <PaletteFieldGroup
                            fields={BUTTON_PRIMARY_FIELDS}
                            themeExtend={themeExtend}
                            palette={palette}
                            paletteDescriptions={PALETTE_DESCRIPTIONS}
                            onChange={handleThemeFieldChange}
                            t={t}
                        />
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeTextIcon fill="#000000" width="20" height="20" />} title={t("WBH_SECONDARY_BUTTON")} description={t("WBH_SECONDARY_BUTTON_DESC")} />
                        <PaletteFieldGroup
                            fields={BUTTON_SECONDARY_FIELDS}
                            themeExtend={themeExtend}
                            palette={palette}
                            paletteDescriptions={PALETTE_DESCRIPTIONS}
                            onChange={handleThemeFieldChange}
                            t={t}
                        />
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeTextIcon fill="#000000" width="20" height="20" />} title={t("WBH_TERTIARY_BUTTON")} description={t("WBH_TERTIARY_BUTTON_DESC")} />
                        <PaletteFieldGroup
                            fields={BUTTON_TERTIARY_FIELDS}
                            themeExtend={themeExtend}
                            palette={palette}
                            paletteDescriptions={PALETTE_DESCRIPTIONS}
                            onChange={handleThemeFieldChange}
                            t={t}
                        />
                    </Card>

                    <Card className="theme-card-margin">
                        <CardTitle icon={<ThemeTextIcon fill="#000000" width="20" height="20" />} title={t("WBH_INVERSE_BUTTON")} description={t("WBH_INVERSE_BUTTON_DESC")} />
                        <PaletteFieldGroup
                            fields={BUTTON_INVERSE_FIELDS}
                            themeExtend={themeExtend}
                            palette={palette}
                            paletteDescriptions={PALETTE_DESCRIPTIONS}
                            onChange={handleThemeFieldChange}
                            t={t}
                        />
                    </Card>
                </div>
            )}

            {/* ── Save Theme Confirmation Modal ────────────────────────────────────── */}
            {showSaveModal && (
                <Modal
                    headerBarMain={<h3 className="modal-header-title">{t("WBH_SAVE_THEME_TITLE")}</h3>}
                    actionCancelLabel={t("WBH_CANCEL")}
                    actionCancelOnSubmit={() => {
                        setOpenPreviewAfterSave(false);
                        setShowSaveModal(false);
                    }}
                    actionSaveLabel={
                        openPreviewAfterSave
                            ? t("WBH_SAVE_AND_PREVIEW_SUBMIT")
                            : t("WBH_SAVE_THEME_SUBMIT")
                    }
                    actionSaveOnSubmit={handleConfirmSaveTheme}
                    popupStyles={{ width: "500px", minHeight: "unset", height: "auto", borderRadius: "12px" }}
                    popupModuleMianStyles={{ minHeight: "unset", padding: "18px 20px 16px 20px" }}
                >
                    <div className="save-theme-modal-container">
                        {/* Scoped overrides for the shared 40px RadioButtons so modal radios render cleanly at 18px with comfortable spacing */}
                        <style>{`
                            .save-theme-modal-container {
                                gap: 20px !important;
                                padding: 20px 22px !important;
                            }
                            .save-theme-modal-container .modal-form-group {
                                gap: 10px !important;
                            }
                            .save-theme-modal-container .radio-wrap.modal-radio-container {
                                display: flex !important;
                                flex-wrap: wrap !important;
                                gap: 12px 36px !important;
                                align-items: center !important;
                                margin: 2px 0 0 !important;
                                line-height: normal !important;
                            }
                            .save-theme-modal-container .radio-wrap.modal-radio-container > div {
                                display: inline-flex !important;
                                align-items: center !important;
                                gap: 10px !important;
                                margin: 0 !important;
                            }
                            .save-theme-modal-container .radio-wrap.modal-radio-container .radio-btn-wrap {
                                float: none !important;
                                display: inline-flex !important;
                                align-items: center !important;
                                justify-content: center !important;
                                width: 18px !important;
                                height: 18px !important;
                                flex-shrink: 0 !important;
                            }
                            .save-theme-modal-container .radio-wrap.modal-radio-container .radio-btn,
                            .save-theme-modal-container .radio-wrap.modal-radio-container .radio-btn-checkmark {
                                width: 18px !important;
                                height: 18px !important;
                                margin: 0 !important;
                                box-sizing: border-box !important;
                            }
                            .save-theme-modal-container .radio-wrap.modal-radio-container .radio-btn-wrap input:checked ~ .radio-btn-checkmark::after {
                                width: 10px !important;
                                height: 10px !important;
                                top: 50% !important;
                                left: 50% !important;
                                transform: translate(-50%, -50%) !important;
                            }
                            .save-theme-modal-container .radio-wrap.modal-radio-container label {
                                margin-left: 0 !important;
                                font-size: 14px !important;
                                font-weight: 500 !important;
                                color: #1E293B !important;
                                line-height: 1.3 !important;
                            }
                        `}</style>
                        {/* Theme Name Input */}
                        <div className="modal-form-group">
                            <label className="modal-field-label">
                                {t("WBH_THEME_NAME")} <span className="required-asterisk">*</span>
                            </label>
                            <input
                                type="text"
                                value={themeName}
                                onChange={(e) => setThemeName(e.target.value)}
                                placeholder={t("WBH_THEME_NAME_PLACEHOLDER")}
                                className="modal-text-input"
                            />
                        </div>

                        {/* Environment (UAT / DEVT / PRO) Radio Buttons */}
                        <div className="modal-form-group">
                            <label className="modal-field-label">
                                {t("WBH_ENVIRONMENT")} <span className="required-asterisk">*</span>
                            </label>
                            <RadioButtons
                                options={ENVIRONMENT_OPTIONS}
                                optionsKey="name"
                                selectedOption={ENVIRONMENT_OPTIONS.find((option) => option.code === environment)}
                                onSelect={(option) => setEnvironment(option.code)}
                                additionalWrapperClass="modal-radio-container"
                            />
                        </div>

                        {/* Theme For (Citizen / Employee) Radio Buttons */}
                        <div className="modal-form-group">
                            <label className="modal-field-label">
                                {t("WBH_THEME_FOR")} <span className="required-asterisk">*</span>
                            </label>
                            <RadioButtons
                                options={USER_TYPE_OPTIONS}
                                optionsKey="name"
                                selectedOption={USER_TYPE_OPTIONS.find((option) => option.code === themeType)}
                                onSelect={(option) => setThemeType(option.code)}
                                additionalWrapperClass="modal-radio-container"
                            />
                        </div>

                        {/* Set as Default Theme Radio Buttons */}
                        <div className="modal-form-group">
                            <label className="modal-field-label">
                                {t("WBH_SET_AS_DEFAULT_THEME")}
                            </label>
                            <RadioButtons
                                options={[
                                    { code: "YES", label: t("WBH_YES"), value: true },
                                    { code: "NO", label: t("WBH_NO"), value: false }
                                ]}
                                optionsKey="label"
                                selectedOption={isDefaultTheme ? { code: "YES", label: t("WBH_YES"), value: true } : { code: "NO", label: t("WBH_NO"), value: false }}
                                onSelect={(val) => setIsDefaultTheme(val.value)}
                                additionalWrapperClass="modal-radio-container"
                            />
                        </div>
                    </div>
                </Modal>
            )}

            {/* ── JSON Preview Modal ─────────────────────────────────────────────────── */}
            {showJsonModal && (
                <Modal
                    headerBarMain={<h3 className="modal-header-title">{t("WBH_THEME_CONFIG_JSON")}</h3>}
                    actionCancelLabel={t("WBH_CLOSE")}
                    actionCancelOnSubmit={() => setShowJsonModal(false)}
                    actionSaveLabel={copiedJson ? t("WBH_COPIED") : t("WBH_COPY_JSON")}
                    actionSaveOnSubmit={handleCopyJson}
                >
                    <div className="json-preview-container">
                        <pre className="json-code-block">
                            {JSON.stringify(compiledFullConfig, null, 2)}
                        </pre>
                    </div>
                </Modal>
            )}

            {/* Toast Notification */}
            {toast && (
                <Toast
                    error={toast.key === "error"}
                    label={toast.label}
                    onClose={() => setToast(null)}
                />
            )}
        </div>
    );
};

export default EmployeeThemeBuilder;