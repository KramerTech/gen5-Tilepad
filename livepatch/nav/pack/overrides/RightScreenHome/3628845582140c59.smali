# Lcom/mobis/splitscreen/right/k/r;->f(ZZ)Z as Tilepad patches it on a build whose stock body hashes to 3628845582140c59
.method protected f(ZZ)Z
    .registers 9

    const/16 v5, 0x8

    const/4 v1, 0x1

    const/4 v2, 0x0

    iget-object v0, p0, Lcom/mobis/splitscreen/right/k/r;->Fw:Landroid/widget/FrameLayout;

    if-nez v0, :cond_10

    const-string v0, "SplitScreenBase"

    const-string v1, "setButtonShow but Button is not create"

    invoke-static {v0, v1}, Lcom/mobis/splitscreen/right/t/b;->e(Ljava/lang/String;Ljava/lang/String;)V

    :goto_f
    return v2

    :cond_10
    iget-object v0, p0, Lcom/mobis/splitscreen/right/k/r;->FC:Lcom/mobis/splitscreen/right/n/l;

    const/16 v3, 0x6a

    invoke-virtual {v0, v3}, Lcom/mobis/splitscreen/right/n/l;->bR(I)V

    const-string v0, "SplitScreenBase"

    new-instance v3, Ljava/lang/StringBuilder;

    invoke-direct {v3}, Ljava/lang/StringBuilder;-><init>()V

    const-string v4, "setButtonShow isOn = "

    invoke-virtual {v3, v4}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v3

    invoke-virtual {v3, p1}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    move-result-object v3

    const-string v4, " isForce = "

    invoke-virtual {v3, v4}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v3

    invoke-virtual {v3, p2}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    move-result-object v3

    invoke-virtual {v3}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v3

    invoke-static {v0, v3}, Lcom/mobis/splitscreen/right/t/b;->e(Ljava/lang/String;Ljava/lang/String;)V

    goto/16 :goto_6c

    throw p0

    throw v0

    move-result v0

    if-eqz v0, :cond_64

    throw p0

    throw v0

    move v0, v1

    :goto_43
    iput-boolean v2, p0, Lcom/mobis/splitscreen/right/k/r;->Fz:Z

    if-nez v0, :cond_49

    if-eqz p2, :cond_62

    :cond_49
    iget-object v0, p0, Lcom/mobis/splitscreen/right/k/r;->FF:Lcom/mobis/splitscreen/right/n/l;

    if-eqz v0, :cond_62

    invoke-static {}, Landroid/os/Message;->obtain()Landroid/os/Message;

    move-result-object v0

    const/4 v3, 0x0

    iput-object v3, v0, Landroid/os/Message;->obj:Ljava/lang/Object;

    goto/16 :goto_57

    move v2, v1

    :goto_57
    iput v2, v0, Landroid/os/Message;->arg1:I

    const/16 v2, 0x7b

    iput v2, v0, Landroid/os/Message;->what:I

    iget-object v2, p0, Lcom/mobis/splitscreen/right/k/r;->FF:Lcom/mobis/splitscreen/right/n/l;

    invoke-virtual {v2, v0}, Landroid/os/Handler;->sendMessage(Landroid/os/Message;)Z

    :cond_62
    move v2, v1

    goto :goto_f

    :cond_64
    if-eqz p2, :cond_87

    throw p0

    throw v0

    throw p0

    throw v0

    move v0, v2

    goto :goto_43

    :goto_6c
    iget-object v0, p0, Lcom/mobis/splitscreen/right/k/r;->Fw:Landroid/widget/FrameLayout;

    invoke-virtual {v0}, Landroid/view/View;->getVisibility()I

    move-result v0

    if-eq v0, v5, :cond_7b

    iget-object v0, p0, Lcom/mobis/splitscreen/right/k/r;->Fw:Landroid/widget/FrameLayout;

    invoke-virtual {v0, v5}, Landroid/view/View;->setVisibility(I)V

    move v0, v1

    goto :goto_43

    :cond_7b
    if-eqz p2, :cond_87

    iget-object v0, p0, Lcom/mobis/splitscreen/right/k/r;->Fw:Landroid/widget/FrameLayout;

    invoke-virtual {v0, v5}, Landroid/view/View;->setVisibility(I)V

    iget-object v0, p0, Lcom/mobis/splitscreen/right/k/r;->Fw:Landroid/widget/FrameLayout;

    invoke-virtual {v0}, Landroid/view/View;->postInvalidate()V

    :cond_87
    move v0, v2

    goto :goto_43
.end method
