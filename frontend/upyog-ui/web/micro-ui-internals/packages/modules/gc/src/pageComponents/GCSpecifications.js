import React, { useState, useMemo, useEffect } from "react";
import {
    FormStep,
    CardLabel,
    TextInput,
    Dropdown,
    CheckBox,
    Toast,
} from "@nudmcdgnpm/digit-ui-react-components";
import { multiUnits, buildFloorOptions } from "../utils";
import GCTenantDetails from "./GCTenantDetails";

/**
 * GCSpecifications Component
 * 
 * Step in the GC Application Wizard:
 * - Supports 3 Occupancy Scenarios:
 *   1. Owner lives here + Rents to tenants (OWNER_AND_TENANTS) -> Ground Floor 0 available for tenants, or Unit 2 / upper floors
 *   2. Entire property rented to tenants (FULLY_RENTED) -> Tenant occupies Ground Floor 0, Owner is non-resident (floor=null)
 *   3. Owner occupies entire property alone (FULL_OWNER) -> 1 unified application, no tenants
 * Tenant add is shown only for OWNER_AND_TENANTS and FULLY_RENTED.
 */
const GCSpecifications = ({ t, config, onSelect, formData }) => {
    // 1. Context & Form Data Variables at the top
    const user = Digit.UserService.getUser().info;
    const stateId = Digit.ULBService.getStateId();
    const specsData = formData?.[config?.key] || {};
    const propertyLoc = formData.gcpropertylocdetails;
    const existingApplications = propertyLoc.existingApplications;
    const existingOwnerApplication = existingApplications.find(
        (app) => app.garbageSpecification.propertyType === "OWNER"
    );
    const existingOwnerFloors = existingOwnerApplication && existingOwnerApplication.floorNo
        ? existingOwnerApplication.floorNo.split(",").map((floor) => floor.trim())
        : [];
    const occupiedFloors = existingApplications
        .filter((app) => app.floorNo)
        .flatMap((app) => app.floorNo.split(",").map((floor) => floor.trim()));
    const tenantOccupiedFloors = occupiedFloors.filter((floor) => !existingOwnerFloors.includes(floor));
    const detectedFloorCount = Number(propertyLoc?.detectedFloorCount) || 1;
    const hasDetectedFloorsFromPT = Boolean(propertyLoc?.detectedFloorCount);
    const inputStyles = { width: user?.type === "EMPLOYEE" ? "50%" : "100%" };

    const {
        oldGarbageId: initOldGarbageId = "",
        typeOfCollection: initTypeOfCollection = "",
        category: initCategory = "",
        subCategory: initSubCategory = "",
        subCategoryType: initSubCategoryType = "",
        specialCategory: initSpecialCategory = "",
        occupancyType: initOccupancyType = "",
        ownerFloor: initOwnerFloor = "0",
        no_of_units: initNoOfUnits = 1,
        isInheritance: initIsInheritance = false,
        tenants: initTenants = [],
    } = specsData;

    const defaultOccupancy = initOccupancyType || (
        existingOwnerApplication && !existingOwnerApplication.floorNo
            ? "FULLY_RENTED"
            : initOwnerFloor === "NONE"
            ? "FULLY_RENTED"
            : "OWNER_AND_TENANTS"
    );
    const parseOwnerFloorList = (val) => {
        if (Array.isArray(val)) return val.map(String).filter(Boolean);
        if (!val || val === "NONE" || val === "NULL") return [];
        return String(val)
            .split(",")
            .map((s) => s.trim())
            .filter(Boolean);
    };
    const initOwnerFloors = parseOwnerFloorList(initOwnerFloor);

    // 2. React State Declarations at the top
    const [oldGarbageId, setOldGarbageId] = useState(initOldGarbageId);
    const [typeOfCollection, setTypeOfCollection] = useState(initTypeOfCollection);
    const [category, setCategory] = useState(initCategory);
    const [subCategory, setSubCategory] = useState(initSubCategory);
    const [subCategoryType, setSubCategoryType] = useState(initSubCategoryType);
    const [specialCategory, setSpecialCategory] = useState(initSpecialCategory);
    const [occupancyType, setOccupancyType] = useState(defaultOccupancy);
    const [ownerFloors, setOwnerFloors] = useState(() => {
        if (defaultOccupancy === "FULLY_RENTED") return [];
        const selectedFloors = (existingOwnerFloors.length > 0 ? existingOwnerFloors : initOwnerFloors)
            .filter((floor) => existingOwnerFloors.includes(floor) || !tenantOccupiedFloors.includes(floor));
        if (selectedFloors.length > 0) return selectedFloors;
        const freeFloor = buildFloorOptions(detectedFloorCount, t)
            .map((floor) => String(floor.code))
            .find((floor) => !tenantOccupiedFloors.includes(floor));
        return freeFloor ? [freeFloor] : [];
    });
    const [no_of_units, setNoOfUnits] = useState(initNoOfUnits || (detectedFloorCount > 1 ? detectedFloorCount : 1));
    const [isInheritance, setIsInheritance] = useState(initIsInheritance);
    const [tenants, setTenants] = useState(initTenants);
    const [toast, setToast] = useState(null);

    useEffect(() => {
        if (toast) {
            const timer = setTimeout(() => setToast(null), 3000);
            return () => clearTimeout(timer);
        }
    }, [toast]);

    // 3. MDMS Data Fetch
    const { data: { CollectionType = [], Categories = [], SubCategories = [], SpeacialCategories = [] } = {} } = Digit.Hooks.useEnabledMDMS(
        stateId,
        "Garbage",
        [{ name: "CollectionType" }, { name: "Categories" }, { name: "SubCategories" }, { name: "SpeacialCategories" }],
        { select: (data) => data?.Garbage }
    );

    // 4. Memoized Dropdown Options
    const collectionTypeOptions = useMemo(
        () =>
            CollectionType.filter((item) => !existingOwnerApplication || multiUnits.includes(item.code)).map((item) => ({
                i18nKey: item.code,
                code: item.code,
                name: item.name,
            })),
        [CollectionType, existingOwnerApplication]
    );
    const categoryOptions = useMemo(() => Categories.map((item) => ({ i18nKey: item.code, code: item.code, name: item.name })), [Categories]);
    const subCategoryOptions = useMemo(() => SubCategories.filter((item) => item.category === category?.code).map((item) => ({ i18nKey: item.subcategory, code: item.subcategory, name: item.name })), [SubCategories, category]);
    const matchedSubCategory = useMemo(() => SubCategories.find((item) => item.category === category?.code && item.subcategory === subCategory?.code), [SubCategories, category, subCategory]);
    const subCategoryTypeOptions = useMemo(() => matchedSubCategory?.subcategorytype?.map((typeItem) => ({ i18nKey: typeItem.code, code: typeItem.code, name: typeItem.name })), [matchedSubCategory]);
    const specialCategoryOptions = useMemo(() => SpeacialCategories.map((opt) => ({ code: opt.code, i18nKey: opt.code, name: opt.name, value: opt.code })), [SpeacialCategories]);

    // 3 Building Occupancy Scenarios
    const occupancyOptions = useMemo(() => [
        {
            code: "OWNER_AND_TENANTS",
            i18nKey: "GC_OCCUPANCY_OWNER_AND_TENANTS",
            name: t("GC_OCCUPANCY_OWNER_AND_TENANTS"),
        },
        {
            code: "FULLY_RENTED",
            i18nKey: "GC_OCCUPANCY_FULLY_RENTED",
            name: t("GC_OCCUPANCY_FULLY_RENTED"),
        },
        {
            code: "FULL_OWNER",
            i18nKey: "GC_OCCUPANCY_FULL_OWNER",
            name: t("GC_OCCUPANCY_FULL_OWNER"),
        },
    ], [t]);

    // Physical floor options (for owner) bounded to detectedFloorCount
    const physicalFloorOptions = useMemo(
        () => buildFloorOptions(detectedFloorCount, t).filter(
            (floor) => existingOwnerFloors.includes(String(floor.code)) || !tenantOccupiedFloors.includes(String(floor.code))
        ),
        [detectedFloorCount, t, existingOwnerFloors, tenantOccupiedFloors]
    );

    const hasMultipleGroundUnits =
        detectedFloorCount === 1 &&
        Array.isArray(propertyLoc?.propertyDetails?.units) &&
        propertyLoc.propertyDetails.units.length > 1;

    // Floor options for tenants bounded to detectedFloorCount (0-B only for single-floor properties with >1 unit)
    const tenantFloorOptions = useMemo(
        () => buildFloorOptions(detectedFloorCount, t, { includeUnit2: hasMultipleGroundUnits }),
        [detectedFloorCount, hasMultipleGroundUnits, t]
    );

    const isMultiCollection = multiUnits.includes(typeOfCollection?.code);

    const handleOccupancyChange = (val) => {
        setOccupancyType(val.code);
        if (val.code === "FULL_OWNER") {
            setOwnerFloors((prev) => {
                const kept = (prev || []).filter((floor) => !tenantOccupiedFloors.includes(floor));
                if (kept.length > 0) return kept;
                const freeFloor = physicalFloorOptions.map((floor) => String(floor.code)).find((floor) => !tenantOccupiedFloors.includes(floor));
                return freeFloor ? [freeFloor] : [];
            });
            setTenants([]);
        } else if (val.code === "FULLY_RENTED") {
            setOwnerFloors([]);
        } else if (val.code === "OWNER_AND_TENANTS") {
            setOwnerFloors((prev) => {
                const kept = (prev || []).filter((floor) => !tenantOccupiedFloors.includes(floor));
                if (kept.length > 0) return kept;
                const freeFloor = physicalFloorOptions.map((floor) => String(floor.code)).find((floor) => !tenantOccupiedFloors.includes(floor));
                return freeFloor ? [freeFloor] : [];
            });
        }
    };

    const toggleOwnerFloor = (floorCode) => {
        const codeStr = String(floorCode);
        if (tenantOccupiedFloors.includes(codeStr)) return;
        const exists = ownerFloors.includes(codeStr);
        let updated;
        if (exists) {
            if (ownerFloors.length <= 1) {
                setToast({
                    warning: true,
                    label: t("GC_OWNER_FLOOR_MIN_ONE"),
                });
                return;
            }
            updated = ownerFloors.filter((f) => f !== codeStr);
        } else {
            updated = [...ownerFloors, codeStr].sort((a, b) => Number(a) - Number(b));
        }
        setOwnerFloors(updated);
    };

    const goNext = () => {
    // 1. Validate occupancy / tenants only when multi-collection
        const activeTenants = !isMultiCollection || occupancyType === "FULL_OWNER" ? [] : tenants;

        if (isMultiCollection && occupancyType !== "FULLY_RENTED" && ownerFloors.length === 0) {
            setToast({
                error: true,
                label: t("GC_OWNER_FLOOR_REQUIRED"),
            });
            return;
        }

        if (activeTenants.some((tenant) => !/^\d{4}-\d{2}-\d{2}$/.test(String(tenant.dateOfBirth || "")) || tenant.dateOfBirth > new Date().toISOString().split("T")[0])) {
            setToast({ error: true, label: t("GC_TENANT_DOB_REQUIRED") });
            return;
        }

        if (existingOwnerApplication && activeTenants.length === 0) {
            setToast({
                error: true,
                label: t("GC_ERR_TENANT_REQUIRED_WHEN_OWNER_NONE"),
            });
            return;
        }

        if (isMultiCollection && occupancyType === "FULLY_RENTED" && activeTenants.length === 0) {
            setToast({
                error: true,
                label: t("GC_ERR_TENANT_REQUIRED_WHEN_OWNER_NONE"),
            });
            return;
        }

        // Check duplicate mobiles among tenants
        const tenantMobiles = activeTenants.map((tn) => tn.mobileNumber?.trim()).filter(Boolean);
        if (new Set(tenantMobiles).size !== tenantMobiles.length) {
            setToast({ error: true, label: t("GC_DUPLICATE_TENANT_MOBILE_ERR") });
            return;
        }

        // Check that tenant mobile numbers do not match owner mobile number(s)
        const ownerMobiles = new Set(
            [
                formData?.owner?.mobileNumber,
                propertyLoc?.ownerInfo?.mobileNumber,
                ...(Array.isArray(propertyLoc?.ownersInfo) ? propertyLoc.ownersInfo.map((o) => o?.mobileNumber) : []),
            ]
                .map((m) => String(m || "").trim())
                .filter(Boolean)
        );
        if (tenantMobiles.some((m) => ownerMobiles.has(m))) {
            setToast({ error: true, label: t("GC_TENANT_OWNER_MOBILE_SAME_ERR") });
            return;
        }

        // Check duplicate floors among tenants
        const tenantFloors = activeTenants.map((tn) => String(tn.floorNo)).filter(Boolean);
        if (new Set(tenantFloors).size !== tenantFloors.length) {
            setToast({ error: true, label: t("GC_DUPLICATE_TENANT_FLOOR_ERR") });
            return;
        }

        if (isMultiCollection && occupancyType === "OWNER_AND_TENANTS" && tenantFloors.some((tf) => ownerFloors.includes(tf))) {
            setToast({ error: true, label: t("GC_OWNER_TENANT_FLOOR_COLLISION_ERR") });
            return;
        }

        let effectiveOwnerFloor = ownerFloors.join(",");
        if (!isMultiCollection) {
            effectiveOwnerFloor = "0";
        } else if (occupancyType === "FULLY_RENTED") {
            effectiveOwnerFloor = "NONE";
        }

        const effectiveTenants = activeTenants;

        const resolvedUnits = isMultiCollection
            ? (hasDetectedFloorsFromPT ? detectedFloorCount : (Number(no_of_units) || 1))
            : 1;

        const data = {
            oldGarbageId,
            typeOfCollection,
            category,
            subCategory,
            subCategoryType,
            specialCategory,
            occupancyType: isMultiCollection ? occupancyType : "FULL_OWNER",
            ownerFloor: effectiveOwnerFloor,
            no_of_units: resolvedUnits,
            isInheritance,
            detectedFloorCount,
            tenants: effectiveTenants,
        };

        onSelect(config.key, data, false);
    };

    const hasValidUnits = !isMultiCollection || hasDetectedFloorsFromPT || Boolean(no_of_units);
    const activeTenantsForValidation = !isMultiCollection || occupancyType === "FULL_OWNER" ? [] : tenants;
    const isFormValid =
        typeOfCollection &&
        category &&
        subCategory &&
        subCategoryType &&
        hasValidUnits &&
        specialCategory &&
        (!isMultiCollection || occupancyType === "FULLY_RENTED" || ownerFloors.length > 0) &&
        (!isMultiCollection || occupancyType !== "FULLY_RENTED" || activeTenantsForValidation.length > 0) &&
        (!existingOwnerApplication || activeTenantsForValidation.length > 0) &&
        activeTenantsForValidation.every((tUnit) => tUnit.floorNo && tUnit.name?.trim().length >= 2 && /^[5-9]\d{9}$/.test(tUnit.mobileNumber));

    const selectedOccupancyObj = occupancyOptions.find((o) => o.code === occupancyType) || occupancyOptions[0];

    return (
        <React.Fragment>
            <FormStep config={config} onSelect={goNext} t={t} isDisabled={!isFormValid}>
                <div>
                    <CardLabel>{t("GC_OLD_GARBAGE_ID")}</CardLabel>
                    <TextInput
                        value={oldGarbageId}
                        placeholder={t("GC_ENTER_OLD_GARBAGE_ID")}
                        style={inputStyles}
                        onChange={(e) => {
                            const value = e.target.value.replace(/\D/g, "");
                            setOldGarbageId(value);
                            if (!value) setIsInheritance(false);
                        }}
                    />

                    <CardLabel>{t("GC_TYPE_OF_COLLECTION")} <span className="astericColor">*</span></CardLabel>
                    <Dropdown
                        option={collectionTypeOptions}
                        optionKey="name"
                        selected={typeOfCollection}
                        select={(val) => {
                            setTypeOfCollection(val);
                            if (!multiUnits.includes(val?.code)) {
                                setNoOfUnits(1);
                            } else if (occupancyType === "FULL_OWNER") {
                                setOccupancyType("OWNER_AND_TENANTS");
                            }
                        }}
                        placeholder={t("GC_SELECT_TYPE")}
                        style={inputStyles}
                        t={t}
                    />

                    {/* Multi-Collection Occupancy Scenarios */}
                    {isMultiCollection && (
                        <>
                            <CardLabel>{t("GC_BUILDING_OCCUPANCY")} <span className="astericColor">*</span></CardLabel>
                            <Dropdown
                                option={occupancyOptions}
                                optionKey="name"
                                selected={selectedOccupancyObj}
                                select={handleOccupancyChange}
                                disable={Boolean(existingOwnerApplication)}
                                style={inputStyles}
                                t={t}
                            />

                            {/* Owner floor selection for owner-occupied and owner-plus-tenant applications */}
                            {(occupancyType === "FULL_OWNER" || occupancyType === "OWNER_AND_TENANTS") && (
                                <div className="gc-owner-floors-block">
                                    <CardLabel>{t("GC_OWNER_OCCUPIED_FLOOR")} <span className="astericColor">*</span></CardLabel>
                                    <div className={`gc-owner-floors-grid ${user?.type === "EMPLOYEE" ? "employee" : ""}`}>
                                        {physicalFloorOptions.map((floorOpt) => {
                                            const isSelected = ownerFloors.includes(String(floorOpt.code));
                                            return (
                                                <button
                                                    key={floorOpt.code}
                                                    type="button"
                                                    className={`gc-owner-floor-pill ${isSelected ? "selected" : ""}`}
                                                    disabled={Boolean(existingOwnerApplication)}
                                                    onClick={() => toggleOwnerFloor(floorOpt.code)}
                                                    aria-pressed={isSelected}
                                                >
                                                    <span className={`gc-owner-floor-check ${isSelected ? "checked" : ""}`}>
                                                        {isSelected ? "✓" : ""}
                                                    </span>
                                                    <span>{floorOpt.name}</span>
                                                </button>
                                            );
                                        })}
                                    </div>
                                </div>
                            )}

                            {/* Scenario 3 Fully Rented Notice */}
                            {occupancyType === "FULLY_RENTED" && (
                                <div className="gc-info-banner success">
                                    <p>
                                        <strong>{t("GC_NOTE")}:</strong> {t("GC_FULLY_RENTED_INFO")}
                                    </p>
                                </div>
                            )}

                            {!hasDetectedFloorsFromPT && (
                                <>
                                    <CardLabel>{t("GC_NO_OF_UNITS")} <span className="astericColor">*</span></CardLabel>
                                    <TextInput value={no_of_units} style={inputStyles} onChange={(e) => setNoOfUnits(e.target.value.replace(/\D/g, ""))} />
                                </>
                            )}
                        </>
                    )}

                    <CardLabel>{t("GC_CATEGORY")} <span className="astericColor">*</span></CardLabel>
                    <Dropdown
                        option={categoryOptions}
                        optionKey="name"
                        selected={category}
                        select={(val) => { setCategory(val); setSubCategory(""); setSubCategoryType(""); }}
                        style={inputStyles}
                        t={t}
                    />

                    <CardLabel>{t("GC_SUB_CATEGORY")} <span className="astericColor">*</span></CardLabel>
                    <Dropdown
                        option={subCategoryOptions}
                        optionKey="name"
                        selected={subCategory}
                        select={(val) => { setSubCategory(val); setSubCategoryType(""); }}
                        style={inputStyles}
                        t={t}
                    />

                    <CardLabel>{t("GC_SUB_CATEGORY_TYPE")} <span className="astericColor">*</span></CardLabel>
                    <Dropdown
                        option={subCategoryTypeOptions}
                        optionKey="name"
                        selected={subCategoryType}
                        select={(val) => setSubCategoryType(val)}
                        style={inputStyles}
                        t={t}
                    />

                    <CardLabel>{t("GC_SPECIAL_CATEGORY")} <span className="astericColor">*</span></CardLabel>
                    <Dropdown option={specialCategoryOptions} optionKey="name" selected={specialCategory} select={(val) => setSpecialCategory(val)} style={inputStyles} t={t} />

                    {oldGarbageId && oldGarbageId.trim().length > 0 && (
                        <div className="gc-inheritance-wrapper">
                            <CheckBox label={t("GC_IS_INHERITANCE")} checked={isInheritance} onChange={(e) => setIsInheritance(e.target.checked)} />
                        </div>
                    )}

                    {isMultiCollection && occupancyType !== "FULL_OWNER" && (
                        <GCTenantDetails
                            t={t}
                            user={user}
                            tenants={tenants}
                            setTenants={setTenants}
                            detectedFloorCount={detectedFloorCount}
                            floorOptions={tenantFloorOptions}
                            ownerFloor={occupancyType === "FULLY_RENTED" ? "NONE" : ownerFloors.join(",")}
                            occupiedFloors={occupiedFloors}
                            setToast={setToast}
                        />
                    )}
                </div>
            </FormStep>

            {toast && (
                <Toast error={toast.error} warning={toast.warning} label={toast.label} onClose={() => setToast(null)} />
            )}
        </React.Fragment>
    );
};

export default GCSpecifications;
