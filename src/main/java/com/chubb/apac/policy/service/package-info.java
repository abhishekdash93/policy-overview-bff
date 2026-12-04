/**
 * Service layer: use cases (policy search, flagging, summary) and transaction boundaries.
 *
 * <p>Depends on {@code domain} only (models and ports). May use {@code @Service} and {@code @Transactional},
 * nothing infrastructure-specific.
 */
package com.chubb.apac.policy.service;
