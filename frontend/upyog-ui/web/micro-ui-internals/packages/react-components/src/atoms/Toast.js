import React, { useEffect, useRef } from "react";
import PropTypes from "prop-types";
import { RoundedCheck, DeleteBtn, ErrorIcon } from "./svgindex";
import ButtonSelector from "./ButtonSelector";

const Toast = (props) => {
  const { duration, onClose, warning, isWarningButtons, error } = props;

  // opt-in: when pass duration(>0) only then auto-close + progress bar, not in warning
  const autoClose = typeof duration === "number" && duration > 0 && !(warning && isWarningButtons);

  const onCloseRef = useRef(onClose);
  useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    if (!autoClose) return;
    const timer = setTimeout(() => {
      onCloseRef.current && onCloseRef.current();
    }, duration);
    return () => clearTimeout(timer);
  }, [autoClose, duration, props.label, error, warning]);

  const ProgressBar = autoClose ? (
    <div className="toast-progress-track">
      <div
        key={props.label}
        className="toast-progress-bar"
        style={{ animationDuration: `${duration}ms` }}
      />
    </div>
  ) : null;

  // class will apply only when progress bar will be active
  const withProgress = autoClose ? " toast-with-progress" : "";

  if (error) {
    return (
      <div className={`toast-success${withProgress}`} style={{ backgroundColor: "red", ...props.style }}>
        <ErrorIcon />
        <h2 style={{ ...props.labelstyle }}>{props.label}</h2>
        {props.isDleteBtn ? <DeleteBtn fill="none" className="toast-close-btn" onClick={props.onClose} /> : null}
        {ProgressBar}
      </div>
    );
  }

  if (warning) {
    return (
      <div>
        <div
          className={`toast-success${withProgress}`}
          style={props?.isWarningButtons ? { backgroundColor: "#EA8A3B", display: "block", ...props.style } : { backgroundColor: "#EA8A3B", ...props.style }}
        >
          {!props?.isWarningButtons ? (
            <div className="toast-success" style={{ backgroundColor: "#EA8A3B", ...props.style }}>
              <ErrorIcon />
              <h2 style={{ marginLeft: "10px" }}>{props.label}</h2>
              {props.isDleteBtn ? <DeleteBtn fill="none" className="toast-close-btn" onClick={props.onClose} /> : null}
            </div>
          ) : (
            <div style={{ display: "flex" }}>
              <ErrorIcon />
              <h2 style={{ marginLeft: "10px" }}>{props.label}</h2>
              {props.isDleteBtn ? <DeleteBtn fill="none" className="toast-close-btn" onClick={props.onClose} /> : null}
            </div>
          )}
          {props?.isWarningButtons ? (
            <div style={{ width: "100%", display: "flex", justifyContent: "flex-end" }}>
              <ButtonSelector theme="border" label={"NO"} onSubmit={props.onNo} style={{ marginLeft: "10px" }} />
              <ButtonSelector label={"YES"} onSubmit={props.onYes} style={{ marginLeft: "10px" }} />
            </div>
          ) : null}
          {ProgressBar}
        </div>
      </div>
    );
  }

  return (
    <div className={`toast-success${withProgress}`} style={{ ...props.style }}>
      <RoundedCheck />
      <h2>{props.label}</h2>
      <DeleteBtn fill="none" className="toast-close-btn" onClick={props.onClose} />
      {ProgressBar}
    </div>
  );
};

Toast.propTypes = {
  label: PropTypes.string,
  onClose: PropTypes.func,
  isDleteBtn: PropTypes.oneOfType([PropTypes.string, PropTypes.bool]),
  duration: PropTypes.number,
};

Toast.defaultProps = {
  label: "",
  onClose: undefined,
  isDleteBtn: "",
};

export default Toast;
