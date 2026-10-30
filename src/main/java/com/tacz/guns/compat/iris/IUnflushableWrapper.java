package com.tacz.guns.compat.iris;

import cn.sh1rocu.tacz.client.render.MultiBufferSource;

/** Exposes the actual Iris buffer so stencil passes can flush before changing render state. */
public interface IUnflushableWrapper {
    MultiBufferSource tacz$getWrapped();
}