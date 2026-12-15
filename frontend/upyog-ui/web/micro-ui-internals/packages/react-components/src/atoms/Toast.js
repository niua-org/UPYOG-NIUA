import React, { useEffect, useRef } from "react";
import PropTypes from "prop-types";
import { RoundedCheck, DeleteBtn, ErrorIcon } from "./svgindex";
import ButtonSelector from "./ButtonSelector";

/**
 * Toast notification (success by default, `error` / `warning` variants).
 *
 * @param {string}   props.label      Message text.
 * @param {boolean}  [props.error]    Error variant.
 * @param {boolean}  [props.warning]  Warning variant.
 * @param {number}   [props.duration] Opt-in. Milliseconds after which the toast auto-closes via `onClose`
 *                                    and a shrinking progress bar is shown. Omit for the previous behaviour.
 *                                    Ignored for warning toasts with YES/NO buttons.
 * @param {Function} [props.onClose]  Close handler (close icon and auto-close).
 */
const Toast = (props) => {
  const { duration, onClose, warning, isWarningButtons, error } = props;

  // opt-in: auto-close + progress bar only when a positive duration is passed
  const autoClose = typeof duration === "number" && duration > 0 && !(warning && isWarningButtons);

  const onCloseRef = useRef(onClose);
  useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    if (!autoClose) return;
    const timer = setTimeout(() => onCloseRef.current && onCloseRef.current(), duration);
    return () => clearTimeout(timer);
  }, [autoClose, duration, props.label, error, warning]);

  const ProgressBar = autoClose ? (
    <div className="toast-progress-track">
      <div className="toast-progress-bar" style={{ animationDuration: `${duration}ms` }} />
    </div>
  ) : null;

  const withProgress = autoClose ? " toast-with-progress" : "";

  if (props.error) {
    return (
      <div className={`toast-success toast-bg-red${withProgress}`} style={props.style}>
        <ErrorIcon />
        <h2 style={props.labelstyle}>{props.label}</h2>
        { props.isDleteBtn ? <DeleteBtn fill="none" className="toast-close-btn" onClick={props.onClose} /> : null }
        {ProgressBar}
      </div>
    );
  }

  if (props.warning) {
    return (
      <div>
        <div className={`toast-success${withProgress}`} style={props?.isWarningButtons ? { backgroundColor: "#EA8A3B", display: "block", ...props.style } : { backgroundColor: "#EA8A3B", ...props.style }}>
          {!props?.isWarningButtons ?
            <div className="toast-success toast-bg-orange" style={props.style}>
              <ErrorIcon />
              <h2 className="rc-employee-module-card-spacing">{props.label}</h2>
              {props.isDleteBtn ? <DeleteBtn fill="none" className="toast-close-btn" onClick={props.onClose} /> : null}
            </div> : <div className="rc-card-based-options-flex-container">
              <ErrorIcon />
              <h2 className="rc-employee-module-card-spacing">{props.label}</h2>
              {props.isDleteBtn ? <DeleteBtn fill="none" className="toast-close-btn" onClick={props.onClose} /> : null}
            </div>
          }
          {props?.isWarningButtons ?
            <div className="rc-toast-fullwidth">
              <ButtonSelector theme="border" label={"NO"} onSubmit={props.onNo} className="rc-employee-module-card-spacing" />
              <ButtonSelector label={"YES"} onSubmit={props.onYes} className="rc-employee-module-card-spacing" />
            </div> : null
          }
          {ProgressBar}
        </div>
      </div>
    );
  }

  return (
    <div className={`toast-success${withProgress}`} style={props?.style}>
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
  isDleteBtn: PropTypes.string,
  duration: PropTypes.number,
};

Toast.defaultProps = {
  label: "",
  onClose: undefined,
  isDleteBtn: ""
};

export default Toast;