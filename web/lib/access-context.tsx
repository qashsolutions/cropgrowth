'use client';
import { createContext, useContext } from 'react';
import type { Access } from './auth';

export const AccessContext = createContext<Access>(null);
export const useAccess = () => useContext(AccessContext);
