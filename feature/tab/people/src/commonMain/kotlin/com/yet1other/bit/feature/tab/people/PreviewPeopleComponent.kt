package com.yet1other.bit.feature.tab.people

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.webhistory.WebNavigationOwner
import com.yet1other.bit.common.decompose.PreviewComponentContext


class PreviewPeopleComponent : ComponentContext by PreviewComponentContext,
    WebNavigationOwner.NoOp, PeopleComponent
