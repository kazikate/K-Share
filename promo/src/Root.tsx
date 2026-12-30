import React from "react";
import { Composition } from "remotion";
import { KSharePromo } from "./KSharePromo";

export const RemotionRoot: React.FC = () => {
  return (
    <>
      <Composition
        id="KSharePromoTR"
        component={KSharePromo}
        durationInFrames={1080}
        fps={60}
        width={1080}
        height={1920}
        defaultProps={{ lang: "tr" as const }}
      />
      <Composition
        id="KSharePromoEN"
        component={KSharePromo}
        durationInFrames={1080}
        fps={60}
        width={1080}
        height={1920}
        defaultProps={{ lang: "en" as const }}
      />
    </>
  );
};
