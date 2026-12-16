import { useEffect, useState } from "react";

export default function useResource(load, id) {
  const [result, setResult] = useState(null);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    if (!load) return;
    const controller = new AbortController();
    const { signal } = controller;

    function finish(values) {
      if (!signal.aborted) setResult({ load, id, version, ...values });
    }

    const promise = id == null ? load(signal) : load(id, signal);
    promise.then(data => finish({ data }), error => finish({ error: error.message }));
    return () => controller.abort();
  }, [load, id, version]);

  const current = result?.load === load && result?.id === id && result?.version === version;
  return {
    loading: Boolean(load && !current),
    data: current ? result.data : undefined,
    error: current ? result.error : undefined,
    refresh: () => setVersion(value => value + 1),
  };
}
