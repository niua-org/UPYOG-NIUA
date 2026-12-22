  import React from "react";
  import { Link } from "react-router-dom";

  // applies a style to the inputs of cells
  const GetCell = (value) => <span className="cell-text">{value}</span>;
  const GetMobCell = (value) => <span className="sla-cell">{value}</span>;

/**
 * TableConfig component renders the table columns in inbox of street Vending employee side
 * @returns Returns columns for the inbox table
 */
  export const TableConfig = (t) => ({
    SV: {
      inboxColumns: (props) => [
        {
          Header: t("SV_APPLICATION_NUMBER"),
          Cell: ({ row }) => {
            return (
              <div>
                <span className="link">
                  
                  <Link to={`${props.parentRoute}/application-details/` + `${row?.original?.searchData?.["applicationNo"]}`}>

                    {row.original?.searchData?.["applicationNo"]}
                  </Link>
                </span>
              </div>
            );
          },
          mobileCell: (original) => GetMobCell(original?.searchData?.applicationNo || original?.searchData?.applicationNumber),
        },

        {
          Header: t("SV_VENDOR_NAME"),
          Cell: ( row ) => {
            return GetCell(`${row?.cell?.row?.original?.searchData?.vendorDetail?.[0]?.["name"]}`)
          },
          mobileCell: (original) => GetMobCell(original?.searchData?.vendorDetail?.[0]?.["name"]),
        }, 

        {
          Header: t("SV_VENDING_TYPE"),
          Cell: ( row ) => {
            return GetCell(`${row?.cell?.row?.original?.searchData?.["vendingActivity"]}`)
          },
          mobileCell: (original) => GetMobCell(original?.searchData?.["vendingActivity"]),
        },
        
        {
          Header: t("SV_VENDING_ZONES"),
          Cell: ( row ) => {
            return GetCell(`${t(row?.cell?.row?.original?.searchData?.["vendingZoneValue"])}`)
          },
          mobileCell: (original) => GetMobCell(t(original?.searchData?.["vendingZoneValue"])),
        },
        
        {
          Header: t("SV_APPLICATION_STATUS"),
          Cell: ({ row }) => {
            const status = row.original?.workflowData?.state?.applicationStatus || row.original?.searchData?.applicationStatus;
            if (!status) return "—";
            const label = t(status);
            return (
              <span className="sv-inbox-status" data-status={status} title={label}>
                <span className="sv-inbox-status-label">{label}</span>
              </span>
            );
          },
          mobileCell: (original) => {
            const status = original?.workflowData?.state?.applicationStatus || original?.searchData?.applicationStatus;
            return status ? <span className="sv-inbox-status" data-status={status}>{t(status)}</span> : "—";
          },
        },
        
      ],
      serviceRequestIdKey: (original) => original?.[t("SV_APPLICATION_NUMBER")]?.props?.children,

      
    },
  });
